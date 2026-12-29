package io.github.gzj2006.waimai.notification;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class MailGateway {
    private final JavaMailSender sender;
    private final String from;
    private final String baseUrl;
    public MailGateway(JavaMailSender sender, @Value("${waimai.mail.from}") String from,
                       @Value("${waimai.public-url}") String baseUrl) {
        this.sender = sender; this.from = from; this.baseUrl = baseUrl.replaceAll("/+$", "");
    }
    public void send(long id, String orderNo, String recipient, String event) {
        String text = switch (event) {
            case "DELIVERING" -> "商家已出餐配送，请留意配送员联系。";
            case "COMPLETED" -> "已收到您的收餐确认，感谢惠顾。";
            case "REFUNDED" -> "商家已拒单，订单金额已全额模拟退款。本系统不涉及真实资金。";
            default -> throw new IllegalArgumentException("Unsupported mail event");
        };
        var mail = new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo(recipient);
        mail.setSubject("外卖系统 · 订单通知");
        mail.setText("订单号 " + orderNo + "\n" + text + "\n查看详情 " + baseUrl + "/orders/" + id
                + "\n请登录后查看。邮件链接不会自动确认收餐。");
        sender.send(mail);
    }
}
