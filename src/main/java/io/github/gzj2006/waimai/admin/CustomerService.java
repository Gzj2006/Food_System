package io.github.gzj2006.waimai.admin;

import io.github.gzj2006.waimai.auth.Account;
import io.github.gzj2006.waimai.catalog.Page;
import io.github.gzj2006.waimai.web.*;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(readOnly=true)
public class CustomerService {
    public enum Type { VIEW,PURCHASE }
    public record Activity(long id,long customerId,String type,long dishId,Long orderId,Integer quantity,Instant at) {}
    private final JdbcClient db;
    private static final RowMapper<Account> ACCOUNT=(r,n)->new Account(r.getLong("id"),r.getString("email"),
            Account.Role.CUSTOMER,r.getBoolean("enabled"),null);
    public CustomerService(JdbcClient db) { this.db=db; }
    private Account customer(long id, boolean lock) {
        return db.sql("SELECT * FROM users WHERE id=? AND role='CUSTOMER'"+(lock?" FOR UPDATE":"")).param(id)
                .query(ACCOUNT).optional().orElseThrow(()->ApiException.notFound("找不到该顾客"));
    }
    public Page<Account> list(String q,Boolean enabled,long page,int size) {
        String where="FROM users WHERE role='CUSTOMER' AND email LIKE ? ESCAPE '!'";
        List<Object> args=new ArrayList<>(List.of(Queries.contains(q)));
        if(enabled!=null) { where+=" AND enabled=?"; args.add(enabled); }
        return Queries.page(db,where,args,"id DESC",ACCOUNT,page,size);
    }
    @Transactional public Account enabled(long id, boolean enabled) {
        customer(id,true);
        db.sql("UPDATE users SET enabled=? WHERE id=?").params(enabled,id).update();
        if(!enabled) db.sql("DELETE FROM sessions WHERE user_id=?").param(id).update();
        return customer(id,false);
    }
    public Page<Activity> activities(long id,Type type,LocalDate from,LocalDate to,long page,int size) {
        customer(id,false);
        if(from!=null&&to!=null&&!from.isBefore(to)) throw ApiException.badRequest("开始日须早于截止日");
        String where="FROM activities WHERE customer_id=?";
        List<Object> args=new ArrayList<>(List.of(id));
        if(type!=null) { where+=" AND type=?"; args.add(type.name()); }
        if(from!=null) { where+=" AND occurred_at>=?"; args.add(Timestamp.from(from.atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant())); }
        if(to!=null) { where+=" AND occurred_at<?"; args.add(Timestamp.from(to.atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant())); }
        return Queries.page(db,where,args,"occurred_at DESC,id DESC",(r,n)->new Activity(r.getLong("id"),
                r.getLong("customer_id"),r.getString("type"),r.getLong("dish_id"),r.getObject("order_id",Long.class),
                r.getObject("quantity",Integer.class),r.getTimestamp("occurred_at").toInstant()),page,size);
    }
}
