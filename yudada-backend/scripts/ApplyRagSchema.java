import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;

/** Idempotent RAG catalogue migration; credentials are read only from environment. */
public class ApplyRagSchema {
    public static void main(String[] args) throws Exception {
        if(args.length!=1) throw new IllegalArgumentException("Usage: ApplyRagSchema.java sql/rag_schema.sql");
        String sql=new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8);
        Class.forName("com.mysql.cj.jdbc.Driver");
        try(Connection c=DriverManager.getConnection(System.getenv("YUDADA_DB_URL"),System.getenv("YUDADA_DB_USER"),System.getenv("YUDADA_DB_PASSWORD"));Statement s=c.createStatement()) {
            s.execute(sql);System.out.println("RAG catalogue schema is ready.");
        }
    }
}
