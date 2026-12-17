package fr.studioniko.automation;

import android.content.Context;
import android.os.Build;
import android.util.Log;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.chaquo.python.Python;
import com.chaquo.python.PyObject;
import com.chaquo.python.android.AndroidPlatform;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class RuntimeVersionEvidenceTest {
    @Test public void actualEmbeddedRuntimeVersions() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        synchronized(Python.class){if(!Python.isStarted())Python.start(new AndroidPlatform(c));}
        Python python=Python.getInstance();
        PyObject builtins=python.getModule("builtins");
        PyObject ssl=python.getModule("ssl");
        String openssl=builtins.callAttr("getattr",ssl,"OPENSSL_VERSION").toString();
        PyObject protocol=builtins.callAttr("getattr",ssl,"PROTOCOL_TLS_CLIENT");
        assertNotNull(ssl.callAttr("SSLContext",protocol));
        PyObject sqlite=python.getModule("sqlite3");
        String declared=builtins.callAttr("getattr",sqlite,"sqlite_version").toString();
        PyObject db=sqlite.callAttr("connect",":memory:");
        String actual;
        try {
            PyObject cursor=db.callAttr("execute","SELECT sqlite_version()");
            actual=cursor.callAttr("fetchone").asList().get(0).toString();
        } finally {db.callAttr("close");}
        assertEquals(declared,actual);
        assertTrue(actual.matches("[0-9]+\\.[0-9]+\\.[0-9]+"));
        assertTrue(openssl.matches("OpenSSL [0-9].+"));
        String pythonVersion=python.getModule("platform").callAttr("python_version").toString();
        assertTrue(pythonVersion.startsWith("3.11."));
        JSONObject report=new JSONObject();
        report.put("abi",Build.SUPPORTED_ABIS[0]);
        report.put("python",pythonVersion);
        report.put("openssl",openssl);
        report.put("sqlite",actual);
        report.put("scope","observed Android instrumentation runtime only");
        report.put("distribution_authorized",false);
        Log.i("NikoRuntimeProof","RC78_RUNTIME_VERSIONS "+report.toString());
    }
}
