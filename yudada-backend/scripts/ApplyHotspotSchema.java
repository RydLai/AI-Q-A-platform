import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;

/** Additive, idempotent migration. Reads database credentials only from environment. */
public class ApplyHotspotSchema {
    public static void main(String[] args) throws Exception {
        if(args.length!=1)throw new IllegalArgumentException("Provide sql/hotspot_schema.sql");
        String sql=new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8);
        Class.forName("com.mysql.cj.jdbc.Driver");
        try(Connection connection=DriverManager.getConnection(System.getenv("YUDADA_DB_URL"),System.getenv("YUDADA_DB_USER"),System.getenv("YUDADA_DB_PASSWORD"));Statement statement=connection.createStatement()) {
            int count=0;for(String command:sql.split(";"))if(!command.trim().isEmpty()){statement.execute(command.trim());count++;}
            System.out.println("Hotspot schema ready: "+count+" CREATE TABLE IF NOT EXISTS statements.");
        }
    }
}
