import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;

/** Run with database credentials in YUDADA_DB_URL, YUDADA_DB_USER, YUDADA_DB_PASSWORD. */
public class ApplySearchSchema {
    public static void main(String[] args) throws Exception {
        if(args.length!=1)throw new IllegalArgumentException("Usage: ApplySearchSchema.java sql/search_schema.sql");
        String ddl=new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8);
        try(Connection c=DriverManager.getConnection(System.getenv("YUDADA_DB_URL"),System.getenv("YUDADA_DB_USER"),System.getenv("YUDADA_DB_PASSWORD"));Statement s=c.createStatement()) {
            s.execute(ddl);
            try(ResultSet r=s.executeQuery("SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='question' AND index_name='idx_search_latest_question'")) {
                r.next();if(r.getInt(1)==0)s.execute("ALTER TABLE question ADD INDEX idx_search_latest_question(appId,isDelete,createTime,id)");
            }
            System.out.println("Search task table and latest-question index are ready.");
        }
    }
}
