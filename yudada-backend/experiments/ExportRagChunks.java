import com.google.gson.*;
import dev.langchain4j.data.document.*;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public class ExportRagChunks {
 public static void main(String[] args)throws Exception {
  JsonObject fixture=JsonParser.parseString(new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8)).getAsJsonObject();
  int[][] configs={{400,50},{800,0},{800,100},{1200,150}};JsonArray output=new JsonArray();
  for(int[] config:configs)for(JsonElement row:fixture.getAsJsonArray("documents")){
   JsonObject doc=row.getAsJsonObject();int index=0;
   for(TextSegment segment:DocumentSplitters.recursive(config[0],config[1]).split(Document.from(doc.get("text").getAsString()))){
    JsonObject chunk=new JsonObject();chunk.addProperty("config",config[0]+"-"+config[1]);chunk.addProperty("documentId",doc.get("id").getAsString());chunk.addProperty("fileName",doc.get("title").getAsString());chunk.addProperty("chunkIndex",++index);chunk.addProperty("text",segment.text());output.add(chunk);
   }
  }
  Files.write(Paths.get(args[1]),new Gson().toJson(output).getBytes(StandardCharsets.UTF_8));System.out.println("Actual LangChain4j chunks: "+output.size());
 }
}
