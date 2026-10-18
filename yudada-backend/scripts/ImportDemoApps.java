import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;

/** Imports only the versioned demo apps; never creates users or changes passwords. */
public class ImportDemoApps {
    private static String text(JsonObject object,String key) { return object.get(key).getAsString(); }
    private static long id(JsonObject object,String key) { return object.get(key).getAsLong(); }
    private static void require(boolean condition,String message) {
        if(!condition) throw new IllegalArgumentException(message);
    }
    private static void validate(JsonArray apps) {
        Set<Long> appIds=new HashSet<>(),questionIds=new HashSet<>(),ruleIds=new HashSet<>();
        for(JsonElement element:apps) {
            JsonObject app=element.getAsJsonObject();
            require(appIds.add(id(app,"id")),"Duplicate app ID");
            require(questionIds.add(id(app,"questionId")),"Duplicate question ID");
            require(!text(app,"appName").trim().isEmpty(),"Empty app name");
            require(app.get("scoringStrategy").getAsInt()==0,"Demo must use local scoring");
            int type=app.get("appType").getAsInt();
            require(type==0 || type==1,"Invalid app type");
            JsonArray questions=app.getAsJsonArray("questions"),rules=app.getAsJsonArray("rules");
            require(questions.size()>0 && questions.size()<=100 && rules.size()>0,"Missing questions or rules");
            Set<String> attributes=new HashSet<>();
            Set<Integer> thresholds=new HashSet<>();
            for(JsonElement ruleElement:rules) {
                JsonObject rule=ruleElement.getAsJsonObject();
                require(ruleIds.add(id(rule,"id")),"Duplicate rule ID");
                require(!text(rule,"resultName").trim().isEmpty(),"Empty rule name");
                if(type==0) thresholds.add(rule.get("resultScoreRange").getAsInt());
                else for(JsonElement prop:rule.getAsJsonArray("resultProp")) attributes.add(prop.getAsString());
            }
            if(type==0) require(thresholds.contains(0),"Missing lowest scoring threshold");
            for(JsonElement questionElement:questions) {
                JsonObject question=questionElement.getAsJsonObject();
                require(!text(question,"title").trim().isEmpty(),"Empty question title");
                JsonArray options=question.getAsJsonArray("options");
                require(options.size()>=2 && options.size()<=26,"Invalid option count");
                Set<String> keys=new HashSet<>(); int correct=0;
                for(JsonElement optionElement:options) {
                    JsonObject option=optionElement.getAsJsonObject(); String key=text(option,"key");
                    require(key.matches("[A-Z]") && keys.add(key),"Duplicate or invalid option key");
                    require(!text(option,"value").trim().isEmpty(),"Empty option");
                    if(type==0) {
                        int score=option.get("score").getAsInt();
                        require(score==0 || score==1,"Invalid score"); correct+=score;
                    } else require(attributes.contains(text(option,"result")),"Missing attribute rule");
                }
                if(type==0) require(correct==1,"Exactly one correct option is required");
            }
            require(questions.toString().getBytes(StandardCharsets.UTF_8).length<65535,"Question bundle exceeds TEXT capacity");
        }
    }
    private static int count(Connection connection,String table,long appId) throws SQLException {
        // table is supplied only by constants in this class.
        try(PreparedStatement statement=connection.prepareStatement("SELECT COUNT(*) FROM "+table+" WHERE appId=? AND isDelete=0")) {
            statement.setLong(1,appId);
            try(ResultSet result=statement.executeQuery()) {result.next();return result.getInt(1);}
        }
    }
    public static void main(String[] args) throws Exception {
        require(args.length==2 && "--apply".equals(args[1]),"Usage: ImportDemoApps.java <fixture.json> --apply");
        JsonObject fixture=JsonParser.parseString(new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8)).getAsJsonObject();
        require(fixture.get("version").getAsInt()==1,"Unsupported fixture version");
        JsonArray apps=fixture.getAsJsonArray("apps"); validate(apps);
        String url=System.getenv("YUDADA_DB_URL"),user=System.getenv("YUDADA_DB_USER"),password=System.getenv("YUDADA_DB_PASSWORD");
        require(url!=null && user!=null && password!=null,"Set YUDADA_DB_URL, YUDADA_DB_USER, YUDADA_DB_PASSWORD");
        Class.forName("com.mysql.cj.jdbc.Driver");
        try(Connection connection=DriverManager.getConnection(url,user,password)) {
            connection.setAutoCommit(false);
            try {
                long owner;
                try(PreparedStatement statement=connection.prepareStatement("SELECT id,userRole FROM `user` WHERE BINARY userAccount=? AND isDelete=0 FOR UPDATE")) {
                    statement.setString(1,text(fixture,"ownerAccount"));
                    try(ResultSet result=statement.executeQuery()) {
                        require(result.next(),"Owner account does not exist");owner=result.getLong(1);
                        require("admin".equals(result.getString(2)),"Owner must be an administrator");
                        require(!result.next(),"Owner account is ambiguous");
                    }
                }
                int created=0,skipped=0,totalQuestions=0,totalRules=0;
                for(JsonElement element:apps) {
                    JsonObject app=element.getAsJsonObject();long appId=id(app,"id");boolean exists=false;
                    try(PreparedStatement statement=connection.prepareStatement("SELECT appName,userId,isDelete FROM app WHERE id=? FOR UPDATE")) {
                        statement.setLong(1,appId);
                        try(ResultSet result=statement.executeQuery()) {
                            if(result.next()) {
                                require(text(app,"appName").equals(result.getString(1)) && owner==result.getLong(2) && result.getInt(3)==0,
                                        "Existing app ID is reserved or has been edited: "+appId);
                                exists=true;
                            }
                        }
                    }
                    if(exists) {
                        require(count(connection,"question",appId)==1 && count(connection,"scoring_result",appId)>0,
                                "Existing demo app is incomplete: "+appId);
                        skipped++;continue;
                    }
                    try(PreparedStatement statement=connection.prepareStatement(
                            "INSERT INTO app (id,appName,appDesc,appIcon,appType,scoringStrategy,reviewStatus,reviewMessage,reviewerId,reviewTime,userId) VALUES (?,?,?,?,?,0,1,?,?,CURRENT_TIMESTAMP,?)")) {
                        statement.setLong(1,appId);statement.setString(2,text(app,"appName"));statement.setString(3,text(app,"appDesc"));
                        statement.setString(4,text(app,"appIcon"));statement.setInt(5,app.get("appType").getAsInt());
                        statement.setString(6,"admin \u5bfc\u5165\u7684\u793a\u4f8b\u5e94\u7528");statement.setLong(7,owner);statement.setLong(8,owner);
                        require(statement.executeUpdate()==1,"App insert failed");
                    }
                    try(PreparedStatement statement=connection.prepareStatement("INSERT INTO question (id,questionContent,appId,userId) VALUES (?,?,?,?)")) {
                        statement.setLong(1,id(app,"questionId"));statement.setString(2,app.getAsJsonArray("questions").toString());
                        statement.setLong(3,appId);statement.setLong(4,owner);
                        require(statement.executeUpdate()==1,"Question insert failed");
                    }
                    for(JsonElement ruleElement:app.getAsJsonArray("rules")) {
                        JsonObject rule=ruleElement.getAsJsonObject();
                        try(PreparedStatement statement=connection.prepareStatement(
                                "INSERT INTO scoring_result (id,resultName,resultDesc,resultPicture,resultProp,resultScoreRange,appId,userId) VALUES (?,?,?,?,?,?,?,?)")) {
                            statement.setLong(1,id(rule,"id"));statement.setString(2,text(rule,"resultName"));
                            statement.setString(3,text(rule,"resultDesc"));statement.setString(4,text(rule,"resultPicture"));
                            if(rule.has("resultProp")) statement.setString(5,rule.getAsJsonArray("resultProp").toString());else statement.setNull(5,Types.VARCHAR);
                            if(rule.has("resultScoreRange")) statement.setInt(6,rule.get("resultScoreRange").getAsInt());else statement.setNull(6,Types.INTEGER);
                            statement.setLong(7,appId);statement.setLong(8,owner);
                            require(statement.executeUpdate()==1,"Rule insert failed");
                        }
                    }
                    require(count(connection,"question",appId)==1 && count(connection,"scoring_result",appId)==app.getAsJsonArray("rules").size(),"Incomplete app data");
                    created++;totalQuestions+=app.getAsJsonArray("questions").size();totalRules+=app.getAsJsonArray("rules").size();
                }
                connection.commit();
                System.out.println("COMMITTED: apps_created="+created+", apps_skipped="+skipped+", questions_created="+totalQuestions+", scoring_rules_created="+totalRules);
            } catch(Exception failure) {connection.rollback();throw failure;}
        }
    }
}
