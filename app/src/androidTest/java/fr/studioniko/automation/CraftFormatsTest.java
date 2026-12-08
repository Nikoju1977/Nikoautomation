package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class CraftFormatsTest {
    @Test public void actualRustSignatures()throws Exception{
        File f=File.createTempFile("craft-",".txt",InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());
        try{
            String[][] cases={{"fLaC","flac"},{"%PDF-1.7","pdf"},{"GIF89a","gif"},{"RIFF0000WAVE","wav"},{"glTF","glb"},{"plain text","unknown"}};
            for(String[] pair:cases){
                try(FileOutputStream out=new FileOutputStream(f)){out.write(pair[0].getBytes(StandardCharsets.US_ASCII));}
                JSONObject result=CraftFormats.inspect(f);
                assertEquals(pair[1],result.getString("extension"));
                assertEquals("signature-only",result.getString("verification"));
                assertEquals(!pair[1].equals("unknown"),result.getBoolean("recognized"));
            }
            try(FileOutputStream out=new FileOutputStream(f)){out.write("fLaC".getBytes(StandardCharsets.US_ASCII));out.write(new byte[8192]);}
            assertEquals(4096,CraftFormats.inspect(f).getInt("bytesExamined"));
        }finally{f.delete();}
    }
}
