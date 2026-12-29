package io.github.gzj2006.waimai.admin;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.github.gzj2006.waimai.catalog.CatalogService;
import io.github.gzj2006.waimai.web.ApiException;
import java.sql.Timestamp;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class SalesService {
    public record Totals(long orderCount,long portions,long dishSalesFen,long deliveryFeeFen,long totalFen) {
        Totals plus(Totals b) { return new Totals(orderCount+b.orderCount,portions+b.portions,dishSalesFen+b.dishSalesFen,deliveryFeeFen+b.deliveryFeeFen,totalFen+b.totalFen); }
    }
    public record Daily(LocalDate date,@JsonUnwrapped Totals totals) {}
    public record DishSales(long storeId,long dishId,String dishName,long portions,long dishSalesFen) {}
    public record Report(LocalDate from,LocalDate to,Totals totals,List<Daily> daily,List<DishSales> byDish) {}
    private final JdbcClient db;
    private final CatalogService catalog;
    public SalesService(JdbcClient db,CatalogService catalog) { this.db=db; this.catalog=catalog; }
    public Report sales(Long store,LocalDate from,LocalDate to) {
        if(from==null||to==null||!from.isBefore(to)||ChronoUnit.DAYS.between(from,to)>366)
            throw ApiException.badRequest("报表日期范围须为 1 至 366 天，截止日不包含在内");
        if(store!=null) catalog.getStore(store);
        String where=" WHERE o.state='COMPLETED' AND o.completed_at>=? AND o.completed_at<?"+(store==null?"":" AND o.store_id=?");
        List<Object> args=new ArrayList<>(List.of(
                Timestamp.from(from.atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant()),
                Timestamp.from(to.atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant())));
        if(store!=null) args.add(store);
        var rows=db.sql("""
                SELECT DATE(TIMESTAMPADD(HOUR,8,o.completed_at)) AS day, COUNT(*) AS orders,
                       SUM(p.portions) AS portions, SUM(o.subtotal_fen) AS dish_sales,
                       SUM(o.delivery_fee_fen) AS fees, SUM(o.total_fen) AS total
                FROM orders o JOIN (SELECT order_id,SUM(quantity) portions FROM order_items GROUP BY order_id) p ON p.order_id=o.id
                """+where+" GROUP BY day ORDER BY day").params(args)
                .query((r,n)->new Daily(r.getDate("day").toLocalDate(),new Totals(r.getLong("orders"),r.getLong("portions"),
                        r.getLong("dish_sales"),r.getLong("fees"),r.getLong("total")))).list();
        Map<LocalDate,Totals> indexed=new HashMap<>();
        rows.forEach(day->indexed.put(day.date(),day.totals()));
        Totals zero=new Totals(0,0,0,0,0), totals=zero;
        List<Daily> daily=new ArrayList<>();
        for(LocalDate day=from;day.isBefore(to);day=day.plusDays(1)) {
            Totals t=indexed.getOrDefault(day,zero);daily.add(new Daily(day,t));totals=totals.plus(t);
        }
        var byDish=db.sql("""
                SELECT o.store_id,i.dish_id,MAX(i.name) AS dish_name,SUM(i.quantity) AS portions,
                       SUM(i.price_fen*i.quantity) AS dish_sales FROM orders o JOIN order_items i ON i.order_id=o.id
                """+where+" GROUP BY o.store_id,i.dish_id ORDER BY dish_sales DESC,i.dish_id").params(args)
                .query((r,n)->new DishSales(r.getLong(1),r.getLong(2),r.getString(3),r.getLong(4),r.getLong(5))).list();
        return new Report(from,to,totals,daily,byDish);
    }
}
