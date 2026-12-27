package vn.owasplab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.context.WebServerApplicationContext;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/** Standalone local HTTP regression check, no JUnit or external system. Run against current flags. */
public final class VerifyLab {
    private static final ObjectMapper JSON=new ObjectMapper();
    private static int passed=0;
    private final String base;
    private final HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL))
            .connectTimeout(Duration.ofSeconds(5)).build();

    private VerifyLab(String base) { this.base=base; }
    private record Reply(int status,JsonNode body) {}
    private Reply send(String method,String path,String json,boolean header) throws Exception {
        HttpRequest.Builder b=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(10));
        if(header) b.header("X-Lab-Demo","fixed-fixture");
        if(json!=null) b.header("Content-Type","application/json");
        b.method(method,json==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json));
        var r=client.send(b.build(),HttpResponse.BodyHandlers.ofString());
        return new Reply(r.statusCode(),JSON.readTree(r.body()));
    }
    private Reply get(String path) throws Exception { return send("GET",path,null,true); }
    private Reply post(String path,String json) throws Exception { return send("POST",path,json,true); }
    private static void check(String name,boolean ok) {
        if(!ok) throw new AssertionError(name);
        passed++;
        System.out.println("PASS "+name);
    }
    private static boolean bool(Reply r,String key) { return r.body.path(key).asBoolean(); }
    private static int num(Reply r,String key) { return r.body.path(key).asInt(); }
    private static String str(Reply r,String key) { return r.body.path(key).asText(); }
    private static String creds(String user,String password) throws Exception {
        return JSON.writeValueAsString(Map.of("username",user,"password",password));
    }
    private void reset(String scope) throws Exception {
        check("reset "+scope,post("/api/demo/reset",JSON.writeValueAsString(Map.of("scope",scope))).status==200);
    }
    private Reply login(String user,String password) throws Exception {
        return post("/api/auth/login",creds(user,password));
    }
    private void test() throws Exception {
        check("loopback header required",send("GET","/lab/modes",null,false).status==403);
        Reply modes=get("/lab/modes");
        check("mode flags",modes.status==200 && str(modes,"A04").equals(DemoMode.version(DemoMode.A04))
                && str(modes,"A07").equals(DemoMode.version(DemoMode.A07))
                && str(modes,"A01").equals(DemoMode.version(DemoMode.A01))
                && str(modes,"A05").equals(DemoMode.version(DemoMode.A05))
                && str(modes,"A10").equals(DemoMode.version(DemoMode.A10)));
        reset("all");
        // A04
        check("A04 invalid registration",post("/api/auth/register",creds("admin01","Example123")).status==400);
        for(String user:List.of("user01","user02")) {
            Reply r=post("/api/auth/register",creds(user,"Example123"));
            check("A04 register "+user,r.status==201 && bool(r,"stored") && str(r,"role").equals("RESIDENT")
                    && str(r,"algorithm").equals(DemoMode.A04?"Argon2id":"SHA-256") && !r.body.has("password_hash"));
        }
        check("A04 duplicate username",post("/api/auth/register",creds("user01","Example123")).status==409);
        Reply compare=get("/api/demo/hash-comparison");
        System.out.println("EVIDENCE A04_COMPARE " + compare.body);
        check("A04 stored hashes compared",compare.status==200 && num(compare,"storedRows")==2
                && bool(compare,"sameSampleEqual")==!DemoMode.A04 && !compare.body.has("hash1"));
        check("A04 valid password",login("user01","Example123").status==200);
        check("A04 invalid password",login("user01","WrongExample123").status==401);
        // A07
        check("A07 anonymous session",get("/api/auth/session").status==200);
        Reply login=login("user01","Example123");
        System.out.println("EVIDENCE A07_LOGIN " + login.body);
        check("A07 real login",login.status==200 && bool(login,"authenticated") && bool(login,"verified")
                && bool(login,"hadPreLoginSession") && bool(login,"rotated")==DemoMode.A07
                && !login.body.has("sessionIdBefore") && !login.body.has("sessionIdAfter"));
        Reply me=get("/api/auth/me");
        check("A07 authenticated session persists",me.status==200 && str(me,"username").equals("user01"));
        check("A07 logout",bool(post("/api/auth/logout","{}"),"invalidated"));
        check("A07 me after logout",get("/api/auth/me").status==401);
        // A01
        check("A01 anonymous denied",get("/api/admin/reports").status==401);
        check("A01 resident login",login("resident01","Example123").status==200);
        Reply resident=get("/api/admin/reports");
        System.out.println("EVIDENCE A01_RESIDENT " + resident.body);
        check("A01 resident policy",resident.status==(DemoMode.A01?403:200)
                && str(resident,"role").equals("RESIDENT") && num(resident,"rowsReturned")== (DemoMode.A01?0:2));
        post("/api/auth/logout","{}");
        check("A01 admin login",login("admin01","Example123").status==200);
        Reply admin=get("/api/admin/reports");
        System.out.println("EVIDENCE A01_ADMIN " + admin.body);
        check("A01 admin allowed",admin.status==200 && str(admin,"role").equals("ADMIN") && num(admin,"rowsReturned")==2);
        post("/api/auth/logout","{}");
        // A05
        Reply normal=post("/api/fees/search",JSON.writeValueAsString(Map.of("name","Parking service")));
        check("A05 normal name",normal.status==200 && normal.body.path("row").path("id").asInt()==203);
        Reply quote=post("/api/fees/search",JSON.writeValueAsString(Map.of("name","O'Brien service")));
        System.out.println("EVIDENCE A05_SEARCH " + quote.body);
        check("A05 quoted name",DemoMode.A05?quote.status==200 && quote.body.path("row").path("id").asInt()==202
                && quote.body.path("parameters").get(0).asText().equals("O'Brien service"):quote.status==500 && quote.body.has("sqlState"));
        check("A05 other input not arbitrary SQL",post("/api/fees/search",JSON.writeValueAsString(Map.of("name","Missing service"))).status==(DemoMode.A05?404:400));
        // A10
        reset("accounts");
        check("A10 input validation",post("/api/transfers","{\"fromAccountId\":1,\"toAccountId\":1,\"amount\":100}").status==400);
        check("A10 insufficient balance",post("/api/transfers","{\"fromAccountId\":1,\"toAccountId\":2,\"amount\":1200}").status==400);
        check("A10 initial balance",num(get("/api/accounts/1"),"balance")==1000);
        Reply transfer=post("/api/transfers","{\"fromAccountId\":1,\"toAccountId\":2,\"amount\":100}");
        System.out.println("EVIDENCE A10_TRANSFER " + transfer.body);
        check("A10 controlled failure",transfer.status==503 && transfer.body.path("before").path("total").asInt()==1500
                && transfer.body.path("afterDebit").path("total").asInt()==1400
                && bool(transfer,"rolledBack")==DemoMode.A10);
        check("A10 persistent post-failure balance",num(get("/api/accounts/1"),"balance")== (DemoMode.A10?1000:900)
                && num(get("/api/accounts/2"),"balance")==500);
        // Account data not automatically reset across requests.
        check("A10 reset restores baseline",post("/api/demo/reset","{\"scope\":\"accounts\"}").status==200
                && num(get("/api/accounts/1"),"balance")==1000);
    }
    public static void main(String[] args) throws Exception {
        try(var ctx=SpringApplication.run(LabApplication.class,"--server.port=0","--spring.main.banner-mode=off")) {
            int port=((WebServerApplicationContext)ctx).getWebServer().getPort();
            new VerifyLab("http://127.0.0.1:"+port).test();
            System.out.println("COMPLETED "+passed+" checks");
        }
    }
}
