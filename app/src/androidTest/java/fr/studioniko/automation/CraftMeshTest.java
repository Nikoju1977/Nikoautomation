package fr.studioniko.automation;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class CraftMeshTest{
    @Test public void actualGeometry()throws Exception{
        File dir=InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir();
        File obj=File.createTempFile("mesh-test-",".obj",dir),stl=File.createTempFile("mesh-test-",".stl",dir),glb=File.createTempFile("mesh-test-",".glb",dir),ply=File.createTempFile("mesh-test-",".ply",dir),back=File.createTempFile("mesh-test-",".obj",dir);
        try{
            byte[] original="v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n".getBytes(StandardCharsets.UTF_8);
            Files.write(obj.toPath(),original);
            CraftMesh.convert(obj,stl,"obj","stl",()->false);assertEquals(134,stl.length());
            CraftMesh.convert(stl,glb,"stl","glb",()->false);assertEquals("glb",CraftFormats.inspect(glb).getString("extension"));
            CraftMesh.convert(glb,back,"glb","obj",()->false);assertTrue(new String(Files.readAllBytes(back.toPath()),StandardCharsets.UTF_8).contains("f "));
            String mesh="ply\nformat ascii 1.0\nelement vertex 3\nproperty float x\nproperty float y\nproperty float z\nelement face 1\nproperty list uchar int vertex_indices\nend_header\n0 0 0\n1 0 0\n0 1 0\n3 0 1 2\n";
            Files.write(ply.toPath(),mesh.getBytes(StandardCharsets.UTF_8));CraftMesh.convert(ply,glb,"ply","glb",()->false);
            assertArrayEquals(original,Files.readAllBytes(obj.toPath()));
            try{CraftMesh.convert(obj,obj,"obj","obj",()->false);fail("Original modified");}catch(IOException expected){}
            try{CraftMesh.convert(obj,glb,"obj","glb",()->true);fail("Cancellation ignored");}catch(IOException expected){}
            byte[] before=Files.readAllBytes(glb.toPath());Files.write(ply.toPath(),new byte[]{1,2,3});
            try{CraftMesh.convert(ply,glb,"ply","glb",()->false);fail("Malformed input");}catch(IOException expected){}
            assertArrayEquals(before,Files.readAllBytes(glb.toPath()));
        }finally{obj.delete();stl.delete();glb.delete();ply.delete();back.delete();}
    }
}
