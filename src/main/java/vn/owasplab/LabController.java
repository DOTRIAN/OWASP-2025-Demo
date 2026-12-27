package vn.owasplab;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.net.InetAddress;
import java.sql.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Standalone loopback lab: synthetic accounts, reports, fees and balances. Never deploy. */
@RestController
public class LabController {
    private static final Logger log = LoggerFactory.getLogger(LabController.class);
    private final LabDatabase db;

    public LabController(LabDatabase db) { this.db = db; }

    @ModelAttribute
    void localOnly(HttpServletRequest request) throws Exception {
        if (!InetAddress.getByName(request.getRemoteAddr()).isLoopbackAddress()
                || !"fixed-fixture".equals(request.getHeader("X-Lab-Demo"))) {
            throw new ResponseStatusException(FORBIDDEN, "Local demonstration only");
        }
    }

    @GetMapping("/lab/modes")
    public Map<String,String> modes() {
        return Map.of("A01",DemoMode.version(DemoMode.A01),"A04",DemoMode.version(DemoMode.A04),
            "A05",DemoMode.version(DemoMode.A05),"A07",DemoMode.version(DemoMode.A07),"A10",DemoMode.version(DemoMode.A10));
    }

    record Credentials(String username, String password) {}
    record SearchInput(String name) {}
    record TransferInput(Integer fromAccountId, Integer toAccountId, Integer amount) {}
    record ResetInput(String scope) {}

    private boolean validCredentials(Credentials input) {
        return input != null && input.username()!=null && input.username().matches("[a-z][a-z0-9_]{2,31}")
                && input.password()!=null && input.password().length()>=1 && input.password().length()<=128;
    }

    @PostMapping("/api/demo/reset")
    public Map<String,Object> reset(@RequestBody ResetInput input, HttpServletRequest request) throws Exception {
        if (input==null || !Set.of("all","auth","accounts").contains(Objects.toString(input.scope(),"")))
            throw new ResponseStatusException(BAD_REQUEST,"Invalid reset scope");
        synchronized (db) {
            db.reset(input.scope());
            if (!"accounts".equals(input.scope())) {
                HttpSession session=request.getSession(false);
                if(session!=null) session.invalidate();
            }
        }
        log.info("[RESET] scope={} modes={}",input.scope(),modes());
        return Map.of("reset",input.scope(),"modes",modes());
    }

    // A04: real registration and stored password hashing, never returns a password/hash.
    @PostMapping("/api/auth/register")
    public ResponseEntity<?> crypto(@RequestBody Credentials input) throws Exception {
        String v=DemoMode.version(DemoMode.A04);
        // Limit public lab registrations to obviously synthetic account names.
        if (!validCredentials(input) || !input.username().matches("user[0-9]{2}") || input.password().length()<8)
            return ResponseEntity.badRequest().body(Map.of("version",v,"result","INVALID_DEMO_CREDENTIALS"));
        synchronized (db) {
            String hash=LabDatabase.hash(input.password());
            try (Connection c=db.open(); PreparedStatement p=c.prepareStatement("INSERT INTO lab_users VALUES (?,?,?)")) {
                p.setString(1,input.username());p.setString(2,hash);p.setString(3,"RESIDENT");
                p.executeUpdate();
            } catch (SQLException e) {
                if ("23505".equals(e.getSQLState()))
                    return ResponseEntity.status(CONFLICT).body(Map.of("version",v,"result","USERNAME_EXISTS"));
                throw e;
            }
            String algorithm=LabDatabase.algorithm(hash);
            log.info("[A04 {}] registered username={} algorithm={} salt={} stored=true",v,input.username(),algorithm,DemoMode.A04);
            return ResponseEntity.status(CREATED).body(Map.of("version",v,"username",input.username(),
                "algorithm",algorithm,"salt",DemoMode.A04,"stored",true,"role","RESIDENT"));
        }
    }

    // Local-only comparison of stored synthetic rows: deliberately no hash values in the API.
    @GetMapping("/api/demo/hash-comparison")
    public ResponseEntity<?> compareHashes() throws SQLException {
        List<Map<String,Object>> accounts=new ArrayList<>();
        List<String> hashes=new ArrayList<>();
        try (Connection c=db.open(); PreparedStatement p=c.prepareStatement(
                "SELECT username,password_hash FROM lab_users WHERE username IN ('user01','user02') ORDER BY username");
             ResultSet r=p.executeQuery()) {
            while(r.next()) {
                String hash=r.getString(2);
                hashes.add(hash);
                accounts.add(Map.of("username",r.getString(1),"algorithm",LabDatabase.algorithm(hash)));
            }
        }
        String v=DemoMode.version(DemoMode.A04);
        if(hashes.size()!=2) return ResponseEntity.status(CONFLICT).body(Map.of("version",v,"result","REGISTER_BOTH_USERS_FIRST"));
        boolean equal=hashes.get(0).equals(hashes.get(1));
        log.info("[A04 {}] compared stored user01/user02 hashes equal={}",v,equal);
        return ResponseEntity.ok(Map.of("version",v,"accounts",accounts,"sameSampleEqual",equal,"storedRows",2));
    }

    // A07: create a pre-authentication session, then authenticate against the stored hash.
    @GetMapping("/api/auth/session")
    public Map<String,Object> session(HttpServletRequest request) {
        HttpSession existing=request.getSession(false);
        if(existing!=null) existing.invalidate();
        request.getSession(true);
        return Map.of("stage","S0","authenticated",false);
    }

    @PostMapping("/api/auth/login")
    public ResponseEntity<?> login(@RequestBody Credentials input, HttpServletRequest request) throws Exception {
        String v=DemoMode.version(DemoMode.A07);
        if(!validCredentials(input)) return ResponseEntity.badRequest().body(Map.of("version",v,"authenticated",false));
        synchronized (db) {
            HttpSession existing=request.getSession(false);
            // Do not keep an old authenticated identity after a new login attempt.
            if(existing!=null && existing.getAttribute("username")!=null) {
                existing.invalidate();
                existing=null;
            }
            String storedHash=null, role=null;
            try (Connection c=db.open(); PreparedStatement p=c.prepareStatement(
                    "SELECT password_hash,user_role FROM lab_users WHERE username=?")) {
                p.setString(1,input.username());
                try (ResultSet r=p.executeQuery()) {
                    if(r.next()) { storedHash=r.getString(1);role=r.getString(2); }
                }
            }
            if(storedHash==null || !LabDatabase.matches(input.password(), storedHash)) {
                log.info("[A07 {}] login rejected",v);
                return ResponseEntity.status(UNAUTHORIZED).body(Map.of("version",v,"authenticated",false,"result","INVALID_CREDENTIALS"));
            }
            HttpSession s=request.getSession(true);
            String before=s.getId();
            if(DemoMode.A07) request.changeSessionId();
            boolean rotated=!before.equals(s.getId());
            s.setAttribute("username", input.username());
            s.setAttribute("epoch", db.authEpoch());
            log.info("[A07 {}] username={} role={} verified=true rotated={}",v,input.username(),role,rotated);
            return ResponseEntity.ok(Map.of("version",v,"authenticated",true,"username",input.username(),
                "role",role,"verified",true,"before","S0","after",rotated?"S1":"S0","rotated",rotated,
                "hadPreLoginSession",existing!=null));
        }
    }

    private record Identity(String username,String role) {}
    private Identity identity(HttpServletRequest request) throws SQLException {
        HttpSession s=request.getSession(false);
        if(s==null || !(s.getAttribute("username") instanceof String username)
                || !Objects.equals(s.getAttribute("epoch"),db.authEpoch())) return null;
        try (Connection c=db.open(); PreparedStatement p=c.prepareStatement("SELECT user_role FROM lab_users WHERE username=?")) {
            p.setString(1,username);
            try(ResultSet r=p.executeQuery()) {
                return r.next()?new Identity(username,r.getString(1)):null;
            }
        }
    }

    @GetMapping("/api/auth/me")
    public ResponseEntity<?> me(HttpServletRequest request) throws SQLException {
        Identity id=identity(request);
        if(id==null) return ResponseEntity.status(UNAUTHORIZED).body(Map.of("authenticated",false));
        return ResponseEntity.ok(Map.of("authenticated",true,"username",id.username(),"role",id.role()));
    }

    @PostMapping("/api/auth/logout")
    public Map<String,Object> logout(HttpServletRequest request) {
        HttpSession s=request.getSession(false);
        if(s!=null) s.invalidate();
        log.info("[A07] logout: session invalidated");
        return Map.of("authenticated",false,"invalidated",true);
    }

    // A01: server-side role comes from the database via the authenticated session.
    @GetMapping("/api/admin/reports")
    public ResponseEntity<?> access(HttpServletRequest request) throws SQLException {
        String v=DemoMode.version(DemoMode.A01);
        Identity id=identity(request);
        boolean authenticated=id!=null;
        boolean allow=authenticated && (!DemoMode.A01 || "ADMIN".equals(id.role()));
        List<Map<String,Object>> report=new ArrayList<>();
        if(allow) {
            try(Connection c=db.open(); Statement stmt=c.createStatement();
                ResultSet rs=stmt.executeQuery("SELECT invoice_id,resident_ref,amount FROM report_demo ORDER BY invoice_id")) {
                while(rs.next()) report.add(Map.of("invoiceId",rs.getInt(1),"residentRef",rs.getString(2),"amount",rs.getInt(3)));
            }
        }
        int status=!authenticated?401:allow?200:403;
        String role=authenticated?id.role():"NONE";
        log.info("[A01 {}] role={} required=ADMIN decision={} rowsReturned={} HTTP={}",v,role,allow?"ALLOW":"DENY",report.size(),status);
        Map<String,Object> response=new LinkedHashMap<>();
        response.put("version",v);response.put("authenticated",authenticated);response.put("role",role);
        response.put("requiredRole","ADMIN");response.put("roleChecked",DemoMode.A01);
        response.put("decision",allow?"ALLOW":"DENY");response.put("rowsReturned",report.size());response.put("reportRows",report);
        return ResponseEntity.status(status).body(response);
    }

    // A05: accept a user-provided search name; V0 only selects fixed teaching queries.
    // Never concatenate arbitrary client data into SQL.
    @PostMapping("/api/fees/search")
    public ResponseEntity<?> query(@RequestBody SearchInput input) throws SQLException {
        String v=DemoMode.version(DemoMode.A05);
        if(input==null || input.name()==null || input.name().isBlank() || input.name().length()>80)
            return ResponseEntity.badRequest().body(Map.of("version",v,"result","INVALID_NAME"));
        String name=input.name();
        try(Connection c=db.open()) {
            if(!DemoMode.A05) {
                String fixedSql=switch(name) {
                    case "O'Brien service" -> "SELECT id,name FROM fees WHERE name = 'O'Brien service'";
                    case "Parking service" -> "SELECT id,name FROM fees WHERE name = 'Parking service'";
                    default -> null;
                };
                if(fixedSql==null) return ResponseEntity.badRequest().body(Map.of("version",v,"result","USE_FIXED_DEMO_NAME"));
                try(Statement s=c.createStatement(); ResultSet rs=s.executeQuery(fixedSql)) {
                    return searchResult(v,fixedSql,List.of(),rs);
                } catch(SQLException e) {
                    log.info("[A05 {}] fixed query failed SQLState={} query={}",v,e.getSQLState(),fixedSql);
                    return ResponseEntity.status(500).body(Map.of("version",v,"result","FIXED_QUERY_ERROR",
                            "sqlState",Objects.toString(e.getSQLState(),"UNKNOWN"),"query",fixedSql,"parameters",List.of()));
                }
            }
            String safeSql="SELECT id,name FROM fees WHERE name = ?";
            try(PreparedStatement p=c.prepareStatement(safeSql)) {
                p.setString(1,name);
                try(ResultSet rs=p.executeQuery()) { return searchResult(v,safeSql,List.of(name),rs); }
            }
        }
    }

    private ResponseEntity<?> searchResult(String v,String sql,List<String> params,ResultSet rs) throws SQLException {
        if(!rs.next()) return ResponseEntity.status(NOT_FOUND).body(Map.of("version",v,"result","NOT_FOUND",
                "query",sql,"parameters",params));
        Map<String,Object> row=Map.of("id",rs.getInt(1),"name",rs.getString(2));
        log.info("[A05 {}] query={} parameterCount={} rowId={}",v,sql,params.size(),row.get("id"));
        return ResponseEntity.ok(Map.of("version",v,"result","EXACT_MATCH","query",sql,"parameters",params,"row",row));
    }

    private static Map<String,Integer> snapshot(Connection c) throws SQLException {
        int a,b,count;
        try(Statement stmt=c.createStatement();ResultSet r=stmt.executeQuery("SELECT balance FROM account_demo ORDER BY id")) {
            if(!r.next()) throw new SQLException("Missing account A"); a=r.getInt(1);
            if(!r.next()) throw new SQLException("Missing account B"); b=r.getInt(1);
        }
        try(Statement stmt=c.createStatement();ResultSet r=stmt.executeQuery("SELECT COUNT(*) FROM ledger_demo")) {
            r.next();count=r.getInt(1);
        }
        return Map.of("a",a,"b",b,"total",a+b,"ledger",count);
    }

    @GetMapping("/api/accounts/{id}")
    public ResponseEntity<?> account(@PathVariable int id) throws SQLException {
        try(Connection c=db.open(); PreparedStatement p=c.prepareStatement("SELECT balance FROM account_demo WHERE id=?")) {
            p.setInt(1,id);
            try(ResultSet r=p.executeQuery()) {
                if(!r.next()) return ResponseEntity.notFound().build();
                return ResponseEntity.ok(Map.of("accountId",id,"balance",r.getInt(1),"snapshot",snapshot(c)));
            }
        }
    }

    // A10: execute the same debit / controlled fault for both modes using persistent H2.
    @PostMapping("/api/transfers")
    public ResponseEntity<?> rollback(@RequestBody TransferInput input) throws SQLException {
        String v=DemoMode.version(DemoMode.A10);
        if(input==null || input.fromAccountId()==null || input.toAccountId()==null || input.amount()==null
                || !Set.of(1,2).contains(input.fromAccountId()) || !Set.of(1,2).contains(input.toAccountId())
                || input.fromAccountId().equals(input.toAccountId()) || input.amount()<=0)
            return ResponseEntity.badRequest().body(Map.of("version",v,"result","INVALID_TRANSFER"));
        synchronized(db) {
            try(Connection c=db.open()) {
                Map<String,Integer> before=snapshot(c);
                if(input.amount() > before.get(input.fromAccountId()==1?"a":"b"))
                    return ResponseEntity.badRequest().body(Map.of("version",v,"result","INSUFFICIENT_BALANCE"));
                if(DemoMode.A10) c.setAutoCommit(false);
                boolean autoCommitAtDebit=c.getAutoCommit();
                log.info("[A10 {}] from={} to={} amount={} before={} autoCommit={}",v,
                        input.fromAccountId(),input.toAccountId(),input.amount(),before,autoCommitAtDebit);
                Map<String,Integer> afterDebit=null;
                boolean rolledBack=false;
                try {
                    try(PreparedStatement p=c.prepareStatement("UPDATE account_demo SET balance=balance-? WHERE id=? AND balance>=?")) {
                        p.setInt(1,input.amount());p.setInt(2,input.fromAccountId());p.setInt(3,input.amount());
                        if(p.executeUpdate()!=1) throw new SQLException("Unexpected debit count");
                    }
                    afterDebit=snapshot(c);
                    log.info("[A10 {}] afterDebit={} controlled failure before credit",v,afterDebit);
                    controlledFailure(); // fixed for BOTH modes; not client-selectable
                    try(PreparedStatement p=c.prepareStatement("UPDATE account_demo SET balance=balance+? WHERE id=?")) {
                        p.setInt(1,input.amount());p.setInt(2,input.toAccountId());p.executeUpdate();
                    }
                    try(PreparedStatement p=c.prepareStatement("INSERT INTO ledger_demo(from_id,to_id,amount) VALUES(?,?,?)")) {
                        p.setInt(1,input.fromAccountId());p.setInt(2,input.toAccountId());p.setInt(3,input.amount());p.executeUpdate();
                    }
                    if(DemoMode.A10) c.commit();
                    return ResponseEntity.ok(Map.of("version",v,"result","TRANSFERRED","snapshot",snapshot(c)));
                } catch(DemoFault e) {
                    if(DemoMode.A10) { c.rollback();rolledBack=true;c.setAutoCommit(true); }
                } catch(SQLException | RuntimeException e) {
                    if(DemoMode.A10) try { c.rollback(); } catch(SQLException rollbackError) { e.addSuppressed(rollbackError); }
                    throw e;
                }
                if(afterDebit==null) throw new SQLException("Debit snapshot missing");
                Map<String,Integer> afterFailure=snapshot(c);
                log.info("[A10 {}] afterFailure={} rolledBack={}",v,afterFailure,rolledBack);
                Map<String,Object> result=new LinkedHashMap<>();
                result.put("version",v);result.put("fixtureFailure",true);
                result.put("failureStep","AFTER_DEBIT_BEFORE_CREDIT");result.put("autoCommitAtDebit",autoCommitAtDebit);
                result.put("before",before);
                // Derive the intermediate state from the actual debit snapshot; assigned before the controlled fault.
                result.put("afterDebit",afterDebit);
                result.put("afterFailure",afterFailure);result.put("rolledBack",rolledBack);
                result.putAll(afterFailure);
                return ResponseEntity.status(503).body(result);
            }
        }
    }

    private static void controlledFailure() { throw new DemoFault(); }
    private static final class DemoFault extends RuntimeException {}
}
