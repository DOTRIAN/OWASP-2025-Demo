package vn.owasplab;

import java.sql.*;

/** Run locally in IntelliJ to inspect only the two synthetic demo registration rows. */
public final class LabDbInspect {
    public static void main(String[] args) throws Exception {
        try(Connection c=DriverManager.getConnection(
                "jdbc:h2:file:./data/owasp-lab;IFEXISTS=TRUE;ACCESS_MODE_DATA=r","sa","");
            PreparedStatement p=c.prepareStatement(
                "SELECT username,password_hash FROM lab_users WHERE username IN ('user01','user02') ORDER BY username");
            ResultSet r=p.executeQuery()) {
            String first=null;
            int count=0;
            boolean equal=false;
            while(r.next()) {
                String hash=r.getString(2);
                System.out.println(r.getString(1)+" | "+LabDatabase.algorithm(hash)+" | "+hash);
                if(first==null) first=hash; else equal=first.equals(hash);
                count++;
            }
            if(count==2) System.out.println("sameSampleEqual="+equal);
            else System.out.println("Register user01 and user02 first.");
        }
    }
}
