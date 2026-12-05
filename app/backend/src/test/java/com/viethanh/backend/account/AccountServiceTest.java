package com.viethanh.backend.account;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.core.io.ClassPathResource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.*;
import org.springframework.mail.javamail.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
class AccountServiceTest {
    private static final String SNAPSHOT = """
            {"version":1,"categories":[],"places":[],"trips":[],"favorites":[],"reviews":[],"visited":[]}
            """;
    JdbcTemplate db;AccountService service;Mail mail;
    static class Mail extends JavaMailSenderImpl {
        SimpleMailMessage delivered;
        @Override public void send(SimpleMailMessage message){delivered=message;}
    }
    @BeforeEach void setup(){
        var source=new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";DB_CLOSE_DELAY=-1","sa","");
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(source);
        db=new JdbcTemplate(source);mail=new Mail();var factory=new StaticListableBeanFactory();factory.addBean("mail",mail);
        service=new AccountService(db,factory.getBeanProvider(JavaMailSender.class),"support@example.test");
    }
    Map<String,Object> register(String email){return service.register(Map.of("email",email,"password","Password123","name","Người dùng"));}
    String header(Map<String,Object> session){return "Bearer "+session.get("token");}
    @Test void registrationStoresOnlySaltedHashes(){
        var session=register("a@example.test");String hash=db.queryForObject("SELECT password_hash FROM app_account",String.class);
        assertTrue(hash.startsWith("pbkdf2$"));assertFalse(hash.contains("Password123"));assertTrue(Passwords.verify("Password123",hash));
        assertEquals(session.get("id"),service.authorize(header(session)));
        assertNotEquals(session.get("token"),db.queryForObject("SELECT token_hash FROM app_session",String.class));
    }
    @Test void incorrectPasswordAndDuplicateEmailAreRejected(){
        register("a@example.test");
        assertThrows(ResponseStatusException.class,()->service.login(Map.of("email","A@EXAMPLE.TEST","password","wrong")));
        assertThrows(ResponseStatusException.class,()->register("A@example.test"));
        assertNotNull(service.login(Map.of("email","A@EXAMPLE.TEST","password","Password123")).get("token"));
    }
    @Test void backupsAreOwnerScopedAndPersistPayloadAsText(){
        var a=register("a@example.test");var b=register("b@example.test");
        service.putBackup((String)a.get("id"),Map.of("revision",0,"payload",SNAPSHOT));
        assertEquals(SNAPSHOT,service.getBackup((String)a.get("id")).get("payload"));
        assertEquals("",service.getBackup((String)b.get("id")).get("payload"));
    }
    @Test void staleUploadNeverOverwritesNewerBackup(){
        String id=(String)register("a@example.test").get("id");
        String second = SNAPSHOT.strip() + "\n\n";
        service.putBackup(id,Map.of("revision",0,"payload",SNAPSHOT));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.putBackup(id,Map.of("revision",0,"payload",SNAPSHOT))).getStatusCode().value());
        service.putBackup(id,Map.of("revision",1,"payload",second));
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> service.putBackup(id,Map.of("revision",1,"payload",SNAPSHOT))).getStatusCode().value());
        assertEquals(second,service.getBackup(id).get("payload"));
    }
    @Test void invalidUploadLeavesExistingBackupAndRevisionIntact() {
        String id = (String) register("a@example.test").get("id");
        service.putBackup(id, Map.of("revision", 0, "payload", SNAPSHOT));
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.putBackup(id, Map.of("revision", 1.5, "payload", SNAPSHOT))).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.putBackup(id, Map.of("revision", 1, "payload",
                        SNAPSHOT.replace("\"places\":[]", "\"places\":[{\"idDiadiem\":1}]")))).getStatusCode().value());
        assertEquals(413, assertThrows(ResponseStatusException.class,
                () -> service.putBackup(id, Map.of("revision", 1, "payload", "ế".repeat(3_000_000)))).getStatusCode().value());
        assertEquals(1L, service.getBackupStatus(id).get("revision"));
        assertEquals(SNAPSHOT, service.getBackup(id).get("payload"));
    }
    @Test void logoutAndExpiryRevokeSessions(){
        var a=register("a@example.test");service.logout(header(a));assertThrows(ResponseStatusException.class,()->service.authorize(header(a)));
        var b=service.login(Map.of("email","a@example.test","password","Password123"));db.update("UPDATE app_session SET expires=0");
        assertThrows(ResponseStatusException.class,()->service.authorize(header(b)));assertThrows(ResponseStatusException.class,()->service.authorize(null));
    }
    @Test void emailResetIsSingleUseAndRevokesSessions(){
        var a=register("a@example.test");service.forgot(Map.of("email","a@example.test"));
        assertNotNull(mail.delivered);String code=mail.delivered.getText().split("\n")[1];
        assertFalse(db.queryForObject("SELECT reset_hash FROM app_account",String.class).equals(code));
        service.reset(Map.of("email","a@example.test","code",code,"password","NewPassword456"));
        assertThrows(ResponseStatusException.class,()->service.reset(Map.of("email","a@example.test","code",code,"password","OtherPassword789")));
        assertThrows(ResponseStatusException.class,()->service.authorize(header(a)));
        assertNotNull(service.login(Map.of("email","a@example.test","password","NewPassword456")));
    }
    @Test void expiredOrIncorrectResetDoesNotChangePassword(){
        register("a@example.test");service.forgot(Map.of("email","a@example.test"));String code=mail.delivered.getText().split("\n")[1];
        assertThrows(ResponseStatusException.class,()->service.reset(Map.of("email","a@example.test","code","wrong","password","NewPassword456")));
        db.update("UPDATE app_account SET reset_expires=0");
        assertThrows(ResponseStatusException.class,()->service.reset(Map.of("email","a@example.test","code",code,"password","NewPassword456")));
        assertNotNull(service.login(Map.of("email","a@example.test","password","Password123")));
    }
    @Test void missingProviderConfigurationHasExplicitError(){
        var oauth=new OAuthController(service,"","","","","http://localhost");
        assertEquals(503,assertThrows(ResponseStatusException.class,()->oauth.start("google","a".repeat(32),"a".repeat(43))).getStatusCode().value());
        assertThrows(ResponseStatusException.class,()->oauth.start("unknown","a".repeat(32),"a".repeat(43)));
    }
    @Test void missingMailConfigurationDoesNotPretendEmailWasSent(){
        register("a@example.test");var factory=new StaticListableBeanFactory();
        var disabled=new AccountService(db,factory.getBeanProvider(JavaMailSender.class),"");
        assertEquals(503,assertThrows(ResponseStatusException.class,()->disabled.forgot(Map.of("email","a@example.test"))).getStatusCode().value());
    }
}
