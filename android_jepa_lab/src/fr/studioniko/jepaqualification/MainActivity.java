package fr.studioniko.jepaqualification;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.io.*;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int PICK = 42;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Button select, test;
    private TextView status;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(p, p, p, p);
        layout.setBackgroundColor(Color.rgb(17, 22, 27));
        TextView title = new TextView(this);
        title.setText("NIKO JEPA · LeWM");
        title.setTextColor(Color.WHITE);
        title.setTextSize(26);
        layout.addView(title);
        select = new Button(this);
        select.setText("Importer predictor.onnx");
        layout.addView(select);
        test = new Button(this);
        test.setText("Vérifier l'inférence locale");
        layout.addView(test);
        status = new TextView(this);
        status.setTextColor(Color.rgb(213, 230, 238));
        status.setTextSize(16);
        status.setText("Test de qualification sur latents synthétiques. Aucun accès Internet.");
        layout.addView(status);
        setContentView(layout);
        test.setEnabled(ModelStore.model(getFilesDir()).isFile());
        select.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, PICK);
        });
        test.setOnClickListener(v -> execute(() -> {
            try (Predictor predictor = new Predictor(ModelStore.model(getFilesDir()))) {
                Predictor.Evidence e = predictor.compare(getAssets().open("reference.bin"));
                return String.format(Locale.FRANCE, "Inférence réelle : %d/3 cas conformes\nErreur max : %.8g\nTemps CPU moyen : %.2f ms\nTest synthétique, pas une analyse d'images.", e.cases, e.maximumError, e.meanMs);
            }
        }));
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        execute(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("Fichier illisible");
                ModelStore.install(input, getFilesDir());
            }
            return "Modèle authentique vérifié. Tu peux lancer l'inférence.";
        });
    }

    private interface Operation { String run() throws Exception; }
    private void execute(Operation action) {
        select.setEnabled(false); test.setEnabled(false);
        status.setText("Traitement local en cours…");
        worker.execute(() -> {
            String message;
            try { message = action.run(); }
            catch (Exception | LinkageError error) { message = "Échec : " + error.toString(); }
            final String result = message;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                status.setText(result);
                select.setEnabled(true);
                test.setEnabled(ModelStore.model(getFilesDir()).isFile());
            });
        });
    }

    @Override protected void onDestroy() { worker.shutdown(); super.onDestroy(); }
}
