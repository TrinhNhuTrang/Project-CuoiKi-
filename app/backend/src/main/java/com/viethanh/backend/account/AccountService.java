package com.viethanh.backend.account;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.SimpleMailMessage;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
@Service
public class AccountService {
    final JdbcTemplate db;private final ObjectProvider<JavaMailSender> mail;
    private final String from;
    public AccountService(JdbcTemplate db,ObjectProvider<JavaMailSender> mail,@Value("${viethanh.auth.mail-from:}")String from){this.db=db;this.mail=mail;this.from=from;}
    static ResponseStatusException error(HttpStatus status,String message){return new ResponseStatusException(status,message);}
    public static String digest(String s){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    static String token(){byte[] b=new byte[32];new SecureRandom().nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    static String email(Object value){String s=String.valueOf(value==null?"":value).trim().toLowerCase(Locale.ROOT);if(s.length()>254||!s.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))throw error(HttpStatus.BAD_REQUEST,"Email không hợp lệ");return s;}
    static String password(Object v){String s=String.valueOf(v==null?"":v);if(s.length()<8||s.length()>256||!s.matches(".*[A-Za-z].*")||!s.matches(".*[0-9].*"))throw error(HttpStatus.BAD_REQUEST,"Mật khẩu cần ít nhất 8 ký tự gồm chữ và số");return s;}
    @Transactional public Map<String,Object> register(Map<String,Object> input){
        String e=email(input.get("email")),p=password(input.get("password")),name=String.valueOf(input.getOrDefault("name","")).trim();
        if(name.length()<2||name.length()>200)throw error(HttpStatus.BAD_REQUEST,"Tên không hợp lệ");
        String id=UUID.randomUUID().toString();
        try{db.update("INSERT INTO app_account(id,email,display_name,password_hash) VALUES(?,?,?,?)",id,e,name,Passwords.hash(p));}
        catch(org.springframework.dao.DuplicateKeyException ex){throw error(HttpStatus.CONFLICT,"Email đã được đăng ký trên máy chủ");}
        return session(id);
    }
    public Map<String,Object> login(Map<String,Object> input){
        String e=email(input.get("email"));var rows=db.queryForList("SELECT id,password_hash FROM app_account WHERE email=?",e);
        String candidate=String.valueOf(input.getOrDefault("password",""));
        if(candidate.length()>256||rows.isEmpty()||!Passwords.verify(candidate,(String)rows.getFirst().get("PASSWORD_HASH")))throw error(HttpStatus.UNAUTHORIZED,"Email hoặc mật khẩu không đúng");
        return session((String)rows.getFirst().get("ID"));
    }
    Map<String,Object> session(String id){
        db.update("DELETE FROM app_session WHERE expires<?",System.currentTimeMillis());
        String raw=token();db.update("INSERT INTO app_session VALUES(?,?,?)",digest(raw),id,System.currentTimeMillis()+7*86400000L);
        var row=db.queryForMap("SELECT email,display_name FROM app_account WHERE id=?",id);
        return Map.of("token",raw,"id",id,"email",row.get("EMAIL"),"name",row.get("DISPLAY_NAME"));
    }
    public String authorize(String header){
        if(header==null||!header.startsWith("Bearer ")||header.length()>150)throw error(HttpStatus.UNAUTHORIZED,"Vui lòng đăng nhập máy chủ");
        var rows=db.queryForList("SELECT account_id FROM app_session WHERE token_hash=? AND expires>?",digest(header.substring(7)),System.currentTimeMillis());
        if(rows.isEmpty())throw error(HttpStatus.UNAUTHORIZED,"Phiên đồng bộ đã hết hạn");return (String)rows.getFirst().get("ACCOUNT_ID");
    }
    public void logout(String header){authorize(header);db.update("DELETE FROM app_session WHERE token_hash=?",digest(header.substring(7)));}
    @Transactional public void forgot(Map<String,Object> input){
        String e=email(input.get("email"));JavaMailSender sender=mail.getIfAvailable();
        if(sender==null||from.isBlank())throw error(HttpStatus.SERVICE_UNAVAILABLE,"Dịch vụ email chưa được cấu hình");
        var rows=db.queryForList("SELECT id FROM app_account WHERE email=?",e);if(rows.isEmpty())return;
        String code=token();db.update("UPDATE app_account SET reset_hash=?,reset_expires=? WHERE email=?",digest(code),System.currentTimeMillis()+15*60000L,e);
        SimpleMailMessage message=new SimpleMailMessage();message.setFrom(from);message.setTo(e);message.setSubject("Khôi phục mật khẩu Việt Hành");message.setText("Mã khôi phục (hết hạn sau 15 phút):\n"+code+"\nNếu bạn không yêu cầu, hãy bỏ qua email này.");
        try{sender.send(message);}catch(Exception failure){throw error(HttpStatus.SERVICE_UNAVAILABLE,"Chưa gửi được email. Vui lòng thử lại sau.");}
    }
    @Transactional public void reset(Map<String,Object> input){
        String e=email(input.get("email")),p=password(input.get("password")),code=String.valueOf(input.getOrDefault("code",""));
        var rows=db.queryForList("SELECT id FROM app_account WHERE email=? AND reset_hash=? AND reset_expires>?",e,digest(code),System.currentTimeMillis());
        if(rows.isEmpty())throw error(HttpStatus.BAD_REQUEST,"Mã không đúng hoặc đã hết hạn");
        String id=(String)rows.getFirst().get("ID");
        int changed=db.update("UPDATE app_account SET password_hash=?,reset_hash=NULL,reset_expires=NULL WHERE id=? AND reset_hash=? AND reset_expires>?",Passwords.hash(p),id,digest(code),System.currentTimeMillis());
        if(changed!=1)throw error(HttpStatus.BAD_REQUEST,"Mã đã được sử dụng");db.update("DELETE FROM app_session WHERE account_id=?",id);
    }
    public Map<String,Object> getBackup(String id){
        return db.query("SELECT revision, payload, updated_at FROM app_backup WHERE account_id=?", (row, index) ->
                Map.<String,Object>of("revision", row.getLong("revision"), "payload", row.getString("payload"),
                        "updatedAt", row.getLong("updated_at")), id)
                .stream().findFirst().orElseGet(() -> Map.of("revision", 0L, "payload", "", "updatedAt", 0L));
    }

    public Map<String,Object> getBackupStatus(String id) {
        return db.query("SELECT revision, updated_at FROM app_backup WHERE account_id=?", (row, index) ->
                Map.<String,Object>of("revision", row.getLong("revision"), "updatedAt", row.getLong("updated_at")), id)
                .stream().findFirst().orElseGet(() -> Map.of("revision", 0L, "updatedAt", 0L));
    }
    @Transactional public Map<String,Object> putBackup(String id,Map<String,Object> input){
        if (!(input.get("payload") instanceof String payload)) {
            throw error(HttpStatus.BAD_REQUEST, "Thiếu dữ liệu bản sao");
        }
        Object expected = input.get("revision");
        if (!(expected instanceof Integer || expected instanceof Long)
                || ((Number) expected).longValue() < 0 || ((Number) expected).longValue() == Long.MAX_VALUE) {
            throw error(HttpStatus.BAD_REQUEST, "Phiên bản bản sao không hợp lệ");
        }
        BackupSnapshot.validate(payload);
        long revision=((Number)expected).longValue(),now=System.currentTimeMillis();
        try{
            if(revision==0)db.update("INSERT INTO app_backup VALUES(?,?,?,?)",id,1,payload,now);
            else if(db.update("UPDATE app_backup SET payload=?,revision=revision+1,updated_at=? WHERE account_id=? AND revision=?",payload,now,id,revision)!=1)throw error(HttpStatus.CONFLICT,"Máy chủ đã có bản sao mới. Tải trạng thái mới trước khi ghi đè.");
        }catch(org.springframework.dao.DuplicateKeyException e){throw error(HttpStatus.CONFLICT,"Máy chủ đã có bản sao. Tải trạng thái trước khi ghi đè.");}
        return Map.of("revision",revision+1,"updatedAt",now);
    }
}
