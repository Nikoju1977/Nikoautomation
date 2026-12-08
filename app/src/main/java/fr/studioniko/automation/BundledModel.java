package fr.studioniko.automation;
import java.io.*;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;

/** Verified streaming install into private storage; never deletes an existing model. */
final class BundledModel {
    interface Source { InputStream open() throws IOException; }
    static void install(File dir, ModelCatalog.Spec spec, Source source, BooleanSupplier cancel, LongConsumer progress) throws Exception {
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Stockage des modèles inaccessible");
        File target=new File(dir,spec.file);
        if(target.isFile())return;
        File temp=File.createTempFile("bundled-",".partial",dir);
        try {
            String hash;
            try(InputStream in=source.open();FileOutputStream out=new FileOutputStream(temp)) {
                hash=ModelCatalog.copyVerified(in,out,ModelCatalog.MAX_BYTES,cancel,progress);
                out.getFD().sync();
            }
            if(!spec.sha.equals(hash))throw new IOException("Empreinte du modèle intégré incorrecte");
            if(cancel.getAsBoolean())throw new IOException("Préparation annulée");
            if(!target.exists()&&!temp.renameTo(target))throw new IOException("Installation du modèle impossible");
        } finally { temp.delete(); }
    }
}
