package io.github.gzj2006.waimai.admin;

import io.github.gzj2006.waimai.auth.*;
import io.github.gzj2006.waimai.web.*;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/mail-tasks")
public class MailController {
    private final AuthService auth;
    private final JdbcClient db;
    private final String mode;
    public record MailTask(long id,long orderId,String event,String recipient,String state,int attempts,Instant sentAt) {}
    public record Queue(String mode,Object tasks) {}
    public MailController(AuthService auth,JdbcClient db,@Value("${waimai.mail.mode}") String mode) {this.auth=auth;this.db=db;this.mode=mode;}
    private void admin(HttpServletRequest r) {auth.requireRole(r.getHeader("Authorization"),Account.Role.ADMIN);}
    @GetMapping public Object list(HttpServletRequest r,@RequestParam(defaultValue="1") long page,@RequestParam(defaultValue="20") int size) {
        admin(r);
        return new Queue(mode,Queries.page(db,"FROM mail_tasks",List.of(),"id DESC",(s,n)->new MailTask(s.getLong("id"),
                s.getLong("order_id"),s.getString("event"),s.getString("recipient"),s.getString("state"),
                s.getInt("attempts"),s.getTimestamp("sent_at")==null?null:s.getTimestamp("sent_at").toInstant()),page,size));
    }
    @PostMapping("/{id}/retry") public Object retry(HttpServletRequest r,@PathVariable long id) {
        admin(r);
        if(db.sql("UPDATE mail_tasks SET state='PENDING',attempts=0,next_attempt_at=NOW(6),lease_token=NULL WHERE id=? AND state='FAILED'").param(id).update()!=1)
            throw ApiException.conflict("MAIL_NOT_FAILED","只可重新排队已失败的邮件任务");
        return java.util.Map.of("state","PENDING");
    }
}
