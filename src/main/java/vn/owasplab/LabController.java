package vn.owasplab;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.FORBIDDEN;

/**
 * Standalone localhost exercises. No real users, roles, invoices, credentials or payment accounts.
 * All fixture values are fixed in source; no request-provided identity, SQL, secret, amount or fault.
 */
@RestController
@RequestMapping("/lab")
public class LabController {
    private static final Logger log = LoggerFactory.getLogger(LabController.class);

    @ModelAttribute
    void localOnly(HttpServletRequest request) throws Exception {
        if (!InetAddress.getByName(request.getRemoteAddr()).isLoopbackAddress()
                || !"fixed-fixture".equals(request.getHeader("X-Lab-Demo"))) {
            throw new ResponseStatusException(FORBIDDEN, "Local demonstration only");
        }
    }

    @GetMapping("/modes")
    public Map<String,String> modes() {
        return Map.of("A01",DemoMode.version(DemoMode.A01),"A04",DemoMode.version(DemoMode.A04),
            "A05",DemoMode.version(DemoMode.A05),"A07",DemoMode.version(DemoMode.A07),"A10",DemoMode.version(DemoMode.A10));
    }

    // A01: executable policy model, not an actual administration endpoint.
    @PostMapping("/a01")
    public ResponseEntity<?> access() throws SQLException {
        String version=DemoMode.version(DemoMode.A01);
        String fixtureRole="RESIDENT";
        boolean authenticated=true; // fixed teaching fixture, not a real login
        boolean allow;
        if (DemoMode.A01) {
            // V1: role-aware policy
            allow=authenticated && "ADMIN".equals(fixtureRole);
        } else {
            // V0: isolated model only checks the authenticated fixture.
            allow=authenticated;
        }
        // Report contains synthetic, fixed rows only. Read them from an isolated H2 DB
        // only when the teaching policy permits; V1 denies before reading the report.
        List<Map<String,Object>> report=new ArrayList<>();
        if(allow) {
            try(Connection c=newDb(); Statement stmt=c.createStatement()) {
                stmt.execute("CREATE TABLE report_demo(invoice_id INT PRIMARY KEY, resident_ref VARCHAR(30), amount INT)");
                stmt.execute("INSERT INTO report_demo VALUES (101,'LAB-A',350),(102,'LAB-B',720)");
                try(ResultSet rs=stmt.executeQuery("SELECT invoice_id,resident_ref,amount FROM report_demo ORDER BY invoice_id")) {
                    while(rs.next()) report.add(Map.of("invoiceId",rs.getInt(1),"residentRef",rs.getString(2),"amount",rs.getInt(3)));
                }
            }
        }
        int status=allow?200:403;
        log.info("[A01 {}] FIXTURE role={} required=ADMIN decision={} rowsReturned={} HTTP={}",
                version,fixtureRole,allow?"ALLOW":"DENY",report.size(),status);
        Map<String,Object> response=new LinkedHashMap<>();
        response.put("version",version);
        response.put("kind","POLICY_FIXTURE");
        response.put("authenticated",authenticated);
        response.put("role",fixtureRole);
        response.put("requiredRole","ADMIN");
        response.put("roleChecked",DemoMode.A01);
        response.put("decision",allow?"ALLOW":"DENY");
        response.put("resource",allow?"SYNTHETIC_REPORT":"NOT_RETURNED");
        response.put("rowsReturned",report.size());
        response.put("reportRows",report);
        return ResponseEntity.status(status).body(response);
    }

    // A04: genuine crypto operations on a fixed synthetic sample only.
    @PostMapping("/a04")
    public Map<String,Object> crypto() throws Exception {
        String sample="synthetic-demo-sample";
        String algorithm; String hash1, hash2; // synthetic fixture only
        boolean equal; boolean verified; boolean wrongSampleRejected;
        if (DemoMode.A04) {
            var encoder=new Argon2PasswordEncoder(16,32,1,19456,2);
            hash1=encoder.encode(sample); hash2=encoder.encode(sample);
            equal=hash1.equals(hash2); verified=encoder.matches(sample,hash1)&&encoder.matches(sample,hash2);
            wrongSampleRejected=!encoder.matches("different-demo-sample",hash1);
            algorithm="Argon2id";
        } else {
            byte[] h1=MessageDigest.getInstance("SHA-256").digest(sample.getBytes(StandardCharsets.UTF_8));
            byte[] h2=MessageDigest.getInstance("SHA-256").digest(sample.getBytes(StandardCharsets.UTF_8));
            hash1=HexFormat.of().formatHex(h1); hash2=HexFormat.of().formatHex(h2);
            equal=MessageDigest.isEqual(h1,h2);
            verified=MessageDigest.isEqual(h1,MessageDigest.getInstance("SHA-256").digest(sample.getBytes(StandardCharsets.UTF_8)));
            wrongSampleRejected=!MessageDigest.isEqual(h1,MessageDigest.getInstance("SHA-256").digest("different-demo-sample".getBytes(StandardCharsets.UTF_8)));
            algorithm="SHA-256";
        }
        String v=DemoMode.version(DemoMode.A04);
        log.info("[A04 {}] algorithm={} sameSampleEqual={} verified={} wrongSampleRejected={}",v,algorithm,equal,verified,wrongSampleRejected);
        // Return full digests ONLY for this hardcoded, non-secret demonstration sample.
        // Never expose hashes of actual user passwords from an authentication service.
        return Map.of("version",v,"algorithm",algorithm,"sample",sample,"hash1",hash1,"hash2",hash2,
            "sameSampleEqual",equal,"verified",verified,"wrongSampleRejected",wrongSampleRejected,"salt",DemoMode.A04);
    }

    private static Connection newDb() throws SQLException {
        // Unique in-memory H2, discarded at close, never an external database.
        return DriverManager.getConnection("jdbc:h2:mem:demo_"+UUID.randomUUID().toString().replace("-",""),"sa","");
    }

    // A05: actual fixed malformed query vs a prepared statement. No external input is accepted.
    @PostMapping("/a05")
    public ResponseEntity<?> query() throws SQLException {
        String v=DemoMode.version(DemoMode.A05);
        try(Connection c=newDb()) {
            try(Statement s=c.createStatement()) {
                s.execute("CREATE TABLE fees(id INT PRIMARY KEY, name VARCHAR(80))");
            }
            try(PreparedStatement p=c.prepareStatement("INSERT INTO fees VALUES (?,?)")) {
                p.setInt(1,202);p.setString(2,"O'Brien service");p.executeUpdate();
            }
            String sampleName="O'Brien service";
            Map<String,Object> fixture=Map.of("id",202,"name",sampleName);
            if(!DemoMode.A05) {
                String fixedSql="SELECT id,name FROM fees WHERE name = 'O'Brien service'";
                // Fixed syntax-error example, NOT concatenation of request data.
                // Deliberately malformed SQL with a quoted fixture; only this literal can run.
                try(Statement s=c.createStatement()) {
                    try(ResultSet rs=s.executeQuery(fixedSql)) {
                        // If a future DB accepts it, report honestly instead of claiming an error.
                        return ResponseEntity.ok(Map.of("version",v,"fixedFixtureQuery","UNEXPECTED_ACCEPTED","hasRow",rs.next(),"query",fixedSql,"fixture",fixture));
                    }
                } catch(SQLException e) {
                    log.info("[A05 {}] fixed fixture query failed SQLState={} query={}",v,e.getSQLState(),fixedSql);
                    return ResponseEntity.status(500).body(Map.of("version",v,"result","FIXED_QUERY_ERROR","sqlState",Objects.toString(e.getSQLState(),"UNKNOWN"),
                         "query",fixedSql,"parameters",List.of(),"fixture",fixture));
                }
            }
            // V1: the same fixture as a bound value, separate from SQL syntax.
            String safeSql="SELECT id,name FROM fees WHERE name = ?";
            try(PreparedStatement p=c.prepareStatement(safeSql)) {
                p.setString(1,sampleName);
                try(ResultSet rs=p.executeQuery()) {
                    if(!rs.next()) return ResponseEntity.status(404).body(Map.of("version",v,"result","NOT_FOUND"));
                    int id=rs.getInt("id");
                    Map<String,Object> row=Map.of("id",id,"name",rs.getString("name"));
                    log.info("[A05 {}] prepared statement query={} parameter={} row={}",v,safeSql,sampleName,row);
                    return ResponseEntity.ok(Map.of("version",v,"result","EXACT_MATCH","id",id,"fixture",fixture,
                            "query",safeSql,"parameters",List.of(sampleName),"row",row));
                }
            }
        }
    }

    // A07: real servlet session exercise; never authenticates or assigns a user/role.
    @PostMapping("/a07")
    public Map<String,Object> session(HttpServletRequest request) {
        // Never return identifiers of a pre-existing session. Start a new throwaway exercise.
        HttpSession existing=request.getSession(false);
        if(existing!=null) existing.invalidate();
        HttpSession s=request.getSession(true);
        String before,after;
        boolean rotated;
        try {
            before=s.getId();
            if(DemoMode.A07) request.changeSessionId();
            after=s.getId();
            rotated=!before.equals(after);
        } finally {
            // This lab session has never authenticated a user.
            s.invalidate();
        }
        // Check the container actually invalidated the session object before displaying IDs.
        boolean invalidated=false;
        try { s.getCreationTime(); }
        catch(IllegalStateException expected) { invalidated=true; }
        if(!invalidated) throw new IllegalStateException("Session invalidation not confirmed");
        String v=DemoMode.version(DemoMode.A07);
        log.info("[A07 {}] retired demo-session IDs before={} after={} rotated={} invalidated=true",
                v,before,after,rotated);
        return Map.of("version",v,"kind","UNAUTHENTICATED_DEMO_SESSION","before","S0",
            "after",rotated?"S1":"S0","sessionIdBefore",before,"sessionIdAfter",after,
            "rotated",rotated,"invalidated",true,"display","RETIRED_LAB_IDS_ONLY");
    }

    private static Map<String,Integer> snapshot(Connection c) throws SQLException {
        int a,b,count;
        try(Statement stmt=c.createStatement();ResultSet r=stmt.executeQuery("SELECT balance FROM account_demo ORDER BY id")) {
            if(!r.next()) throw new SQLException("Missing fixture account A"); a=r.getInt(1);
            if(!r.next()) throw new SQLException("Missing fixture account B"); b=r.getInt(1);
        }
        try(Statement stmt=c.createStatement();ResultSet r=stmt.executeQuery("SELECT COUNT(*) FROM ledger_demo")) {
            r.next();count=r.getInt(1);
        }
        return Map.of("a",a,"b",b,"total",a+b,"ledger",count);
    }

    // A10: actual database writes on a disposable H2 fixture. Fault is fixed, not request-controlled.
    @PostMapping("/a10")
    public ResponseEntity<?> rollback() throws SQLException {
        String v=DemoMode.version(DemoMode.A10);
        try(Connection c=newDb()) {
            try(Statement s=c.createStatement()) {
                s.execute("CREATE TABLE account_demo(id INT PRIMARY KEY, balance INT)");
                s.execute("INSERT INTO account_demo VALUES(1,1000),(2,500)");
                s.execute("CREATE TABLE ledger_demo(id INT PRIMARY KEY)");
            }
            Map<String,Integer> before=snapshot(c);
            if(DemoMode.A10) c.setAutoCommit(false);
            boolean autoCommitAtDebit=c.getAutoCommit();
            log.info("[A10 {}] before={} autoCommit={}",v,before,autoCommitAtDebit);
            Map<String,Integer> afterDebit=null;
            boolean rolledBack=false;
            try {
                try(PreparedStatement p=c.prepareStatement("UPDATE account_demo SET balance=balance-? WHERE id=?")) {
                    p.setInt(1,100);p.setInt(2,1);
                    if(p.executeUpdate()!=1) throw new SQLException("Unexpected fixture update count");
                }
                afterDebit=snapshot(c);
                log.info("[A10 {}] afterDebit={} controlled fixture exception before credit",v,afterDebit);
                // Fixed exception before credit, for BOTH versions.
                throw new DemoFault();
            } catch(DemoFault e) {
                if(DemoMode.A10) { c.rollback();rolledBack=true;c.setAutoCommit(true); }
            } catch(SQLException | RuntimeException e) {
                if(DemoMode.A10) {
                    try { c.rollback(); } catch(SQLException rollbackError) { e.addSuppressed(rollbackError); }
                }
                throw e;
            }
            // Real snapshots before debit, after debit, and after handling the fault.
            if(afterDebit==null) throw new SQLException("Debit snapshot missing");
            Map<String,Integer> afterFailure=snapshot(c);
            log.info("[A10 {}] afterFailure={} rolledBack={}",v,afterFailure,rolledBack);
            Map<String,Object> result=new LinkedHashMap<>();
            result.put("version",v); result.put("fixtureFailure",true);
            result.put("failureStep","AFTER_DEBIT_BEFORE_CREDIT");
            result.put("autoCommitAtDebit",autoCommitAtDebit);
            result.put("before",before); result.put("afterDebit",afterDebit); result.put("afterFailure",afterFailure);
            result.put("rolledBack",rolledBack);
            result.putAll(afterFailure);
            return ResponseEntity.status(503).body(result);
        }
    }
    private static final class DemoFault extends RuntimeException {}
}
