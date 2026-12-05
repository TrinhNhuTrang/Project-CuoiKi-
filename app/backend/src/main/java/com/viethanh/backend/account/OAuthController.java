package com.viethanh.backend.account;
import org.springframework.web.bind.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import tools.jackson.databind.json.JsonMapper;
import java.net.*;
import java.net.http.*;
import java.net.http.HttpRequest;
import java.util.*;
import java.util.concurrent.*;
@RestController @RequestMapping("/api/account/oauth")
public class OAuthController {
    record Pending(String provider,String nonce,String appState,String challenge,long expires){}
    record Handoff(String account,String challenge,long expires){}
    private final AccountService accounts;private final String googleId,googleSecret,appleId,appleSecret,base;
    private final ConcurrentHashMap<String,Pending> pending=new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String,Handoff> handoffs=new ConcurrentHashMap<>();
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final JsonMapper json=JsonMapper.builder().build();
    public OAuthController(AccountService a,@Value("${viethanh.auth.google-client-id:}")String gi,@Value("${viethanh.auth.google-client-secret:}")String gs,@Value("${viethanh.auth.apple-client-id:}")String ai,@Value("${viethanh.auth.apple-client-secret:}")String as,@Value("${viethanh.auth.public-url:}")String b){accounts=a;googleId=gi;googleSecret=gs;appleId=ai;appleSecret=as;base=b.replaceAll("/+$","");}
    private String client(String p){if(!p.equals("google")&&!p.equals("apple"))throw AccountService.error(HttpStatus.BAD_REQUEST,"Nhà cung cấp không hợp lệ");return p.equals("google")?googleId:appleId;}
    private static String enc(String v){return URLEncoder.encode(v,java.nio.charset.StandardCharsets.UTF_8);}
    @GetMapping("/start") public Map<String,String> start(@RequestParam String provider,@RequestParam String appState,@RequestParam String challenge){
        String id=client(provider),secret=provider.equals("google")?googleSecret:appleSecret;
        if(id.isBlank()||secret.isBlank())throw AccountService.error(HttpStatus.SERVICE_UNAVAILABLE,"Đăng nhập "+provider+" chưa được cấu hình. Bạn vẫn có thể đăng nhập bằng tài khoản trên thiết bị.");
        if(!appState.matches("[A-Za-z0-9_-]{32,100}")||!challenge.matches("[A-Za-z0-9_-]{43}"))throw AccountService.error(HttpStatus.BAD_REQUEST,"Yêu cầu đăng nhập không hợp lệ");
        long now=System.currentTimeMillis();pending.entrySet().removeIf(e->e.getValue().expires<now);handoffs.entrySet().removeIf(e->e.getValue().expires<now);
        if(pending.size()>1000)throw AccountService.error(HttpStatus.TOO_MANY_REQUESTS,"Vui lòng thử lại sau");
        String state=AccountService.token(),nonce=AccountService.token();pending.put(state,new Pending(provider,nonce,appState,challenge,now+10*60000));
        String url=(provider.equals("google")?"https://accounts.google.com/o/oauth2/v2/auth":"https://appleid.apple.com/auth/authorize")+"?client_id="+enc(id)+"&redirect_uri="+enc(base+"/api/account/oauth/callback/"+provider)+"&response_type=code&scope="+enc(provider.equals("google")?"openid email profile":"name email")+"&state="+enc(state)+"&nonce="+enc(nonce);
        if(provider.equals("apple"))url+="&response_mode=form_post";
        return Map.of("url",url);
    }
    @RequestMapping(value="/callback/{provider}",method={RequestMethod.GET,RequestMethod.POST})
    public ResponseEntity<Void> callback(@PathVariable String provider,@RequestParam String state,@RequestParam(required=false)String code,@RequestParam(required=false)String error)throws Exception {
        Pending p=pending.remove(state);if(p==null||p.expires<System.currentTimeMillis()||!p.provider.equals(provider))throw AccountService.error(HttpStatus.BAD_REQUEST,"Phiên đăng nhập hết hạn");
        if(error!=null||code==null)return redirect("viethanh://auth?state="+enc(p.appState)+"&error=cancelled");
        try{
            String tokenEndpoint=provider.equals("google")?"https://oauth2.googleapis.com/token":"https://appleid.apple.com/auth/token";
            String secret=provider.equals("google")?googleSecret:appleSecret;
            String form="grant_type=authorization_code&client_id="+enc(client(provider))+"&client_secret="+enc(secret)+"&code="+enc(code)+"&redirect_uri="+enc(base+"/api/account/oauth/callback/"+provider);
            HttpResponse<String> response=http.send(HttpRequest.newBuilder(URI.create(tokenEndpoint)).timeout(java.time.Duration.ofSeconds(15)).header("Content-Type","application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(form)).build(),HttpResponse.BodyHandlers.ofString());
            if(response.statusCode()!=200)throw new IllegalArgumentException();
            String raw=json.readTree(response.body()).path("id_token").asText();SignedJWT jwt=SignedJWT.parse(raw);
            if(!"RS256".equals(jwt.getHeader().getAlgorithm().getName()))throw new IllegalArgumentException();
            String keysUrl=provider.equals("google")?"https://www.googleapis.com/oauth2/v3/certs":"https://appleid.apple.com/auth/keys";
            var keyResponse=http.send(HttpRequest.newBuilder(URI.create(keysUrl)).timeout(java.time.Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofString());
            if(keyResponse.statusCode()!=200)throw new IllegalArgumentException();
            var key=JWKSet.parse(keyResponse.body()).getKeyByKeyId(jwt.getHeader().getKeyID());
            if(!(key instanceof RSAKey rsa)||!jwt.verify(new RSASSAVerifier(rsa.toRSAPublicKey())))throw new IllegalArgumentException();
            var claims=jwt.getJWTClaimsSet();String issuer=claims.getIssuer();
            boolean issuerOk=provider.equals("google")?Set.of("https://accounts.google.com","accounts.google.com").contains(issuer):"https://appleid.apple.com".equals(issuer);
            long now=System.currentTimeMillis();
            if(!issuerOk||!claims.getAudience().contains(client(provider))||claims.getExpirationTime()==null||claims.getExpirationTime().getTime()<now||!p.nonce.equals(claims.getStringClaim("nonce"))||claims.getSubject()==null)throw new IllegalArgumentException();
            String account=identity(provider,claims.getSubject(),claims.getStringClaim("email"),String.valueOf(claims.getClaim("email_verified")),claims.getStringClaim("name"));
            String handoff=AccountService.token();handoffs.put(handoff,new Handoff(account,p.challenge,now+60000));
            return redirect("viethanh://auth?state="+enc(p.appState)+"&code="+enc(handoff));
        }catch(Exception ex){return redirect("viethanh://auth?state="+enc(p.appState)+"&error=verification_failed");}
    }
    private String identity(String provider,String subject,String email,String verified,String name){
        return new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.support.JdbcTransactionManager(accounts.db.getDataSource())).execute(status->{
            var existing=accounts.db.queryForList("SELECT account_id FROM app_identity WHERE provider=? AND subject=?",provider,subject);
            if(!existing.isEmpty())return (String)existing.getFirst().get("ACCOUNT_ID");
            if(!"true".equalsIgnoreCase(verified))throw new IllegalArgumentException();
            String normalized=AccountService.email(email);
            // Never silently link a pre-existing password account using an OAuth email claim.
            if(!accounts.db.queryForList("SELECT id FROM app_account WHERE email=?",normalized).isEmpty())throw new IllegalArgumentException("Đăng nhập bằng mật khẩu để liên kết tài khoản");
            String id=UUID.randomUUID().toString();
            accounts.db.update("INSERT INTO app_account(id,email,display_name,password_hash) VALUES(?,?,?,?)",id,normalized,name==null?"Du khách Việt Hành":name,Passwords.hash(AccountService.token()));
            accounts.db.update("INSERT INTO app_identity VALUES(?,?,?)",provider,subject,id);return id;
        });
    }
    @PostMapping("/exchange") public Map<String,Object> exchange(@RequestBody Map<String,String> in){
        Handoff h=handoffs.remove(in.getOrDefault("code",""));
        try{
            String challenge=Base64.getUrlEncoder().withoutPadding().encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(in.getOrDefault("verifier","").getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
            if(h==null||h.expires<System.currentTimeMillis()||!java.security.MessageDigest.isEqual(challenge.getBytes(),h.challenge.getBytes()))throw new IllegalArgumentException();
            return accounts.session(h.account);
        }catch(Exception e){throw AccountService.error(HttpStatus.UNAUTHORIZED,"Mã đăng nhập không hợp lệ hoặc đã hết hạn");}
    }
    private ResponseEntity<Void> redirect(String url){return ResponseEntity.status(303).location(URI.create(url)).build();}
}
