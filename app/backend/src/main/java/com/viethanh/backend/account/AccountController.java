package com.viethanh.backend.account;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController @RequestMapping("/api/account")
public class AccountController {
    private final AccountService service;
    private final java.util.concurrent.ConcurrentHashMap<String,java.util.ArrayDeque<Long>> attempts=new java.util.concurrent.ConcurrentHashMap<>();
    public AccountController(AccountService s){service=s;}
    private void rate(jakarta.servlet.http.HttpServletRequest request){String key=request.getRemoteAddr();long now=System.currentTimeMillis();if(attempts.size()>10000)attempts.clear();var q=attempts.computeIfAbsent(key,k->new java.util.ArrayDeque<>());synchronized(q){while(!q.isEmpty()&&q.peekFirst()<now-60000)q.removeFirst();if(q.size()>=20)throw AccountService.error(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS,"Vui lòng thử lại sau 1 phút");q.addLast(now);}}
    @PostMapping("/register") public Map<String,Object> register(@RequestBody Map<String,Object> in,jakarta.servlet.http.HttpServletRequest req){rate(req);return service.register(in);}
    @PostMapping("/login") public Map<String,Object> login(@RequestBody Map<String,Object> in,jakarta.servlet.http.HttpServletRequest req){rate(req);return service.login(in);}
    @PostMapping("/logout") public Map<String,Boolean> logout(@RequestHeader(value="Authorization",required=false)String h){service.logout(h);return Map.of("ok",true);}
    @PostMapping("/forgot") public Map<String,Boolean> forgot(@RequestBody Map<String,Object> in,jakarta.servlet.http.HttpServletRequest req){rate(req);service.forgot(in);return Map.of("ok",true);}
    @PostMapping("/reset") public Map<String,Boolean> reset(@RequestBody Map<String,Object> in,jakarta.servlet.http.HttpServletRequest req){rate(req);service.reset(in);return Map.of("ok",true);}
    @GetMapping("/backup") public Map<String,Object> backup(@RequestHeader(value="Authorization",required=false)String h){return service.getBackup(service.authorize(h));}
    @GetMapping("/backup/status")
    public Map<String,Object> backupStatus(@RequestHeader(value="Authorization",required=false) String header) {
        return service.getBackupStatus(service.authorize(header));
    }
    @PutMapping("/backup") public Map<String,Object> backup(@RequestHeader(value="Authorization",required=false)String h,@RequestBody Map<String,Object> in){return service.putBackup(service.authorize(h),in);}
}
