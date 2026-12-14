package fr.assistlink.controller;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private EditText hostInput;
    private EditText codeInput;
    private TextView status;
    private Button refreshButton;
    private Button lockButton;
    private Button notepadButton;
    private Button disconnectButton;
    private String token;
    private String baseUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
    }

    private void buildUi() {
        int pad = dp(18);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xFFF6F8FC);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);

        TextView title = new TextView(this);
        title.setText("AssistLink");
        title.setTextSize(28);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xFF132238);
        content.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Téléassistance locale — la personne devant le PC doit approuver chaque connexion.");
        subtitle.setTextSize(15);
        subtitle.setTextColor(0xFF40536B);
        subtitle.setPadding(0, dp(4), 0, dp(14));
        content.addView(subtitle);

        TextView hostLabel = label("Adresse de l’ordinateur (ex. http://192.168.1.20:8765)");
        content.addView(hostLabel);
        hostInput = new EditText(this);
        hostInput.setSingleLine(true);
        hostInput.setHint("http://adresse:8765");
        hostInput.setInputType(0x00000011);
        content.addView(hostInput, matchWrap());

        TextView codeLabel = label("Code affiché sur l’ordinateur");
        content.addView(codeLabel);
        codeInput = new EditText(this);
        codeInput.setSingleLine(true);
        codeInput.setHint("Code d’appairage");
        codeInput.setInputType(0x00000001 | 0x00001000);
        content.addView(codeInput, matchWrap());

        Button connect = button("Demander une connexion");
        content.addView(connect, matchWrap());
        connect.setOnClickListener(v -> connect());

        status = new TextView(this);
        status.setText("Déconnecté. Saisissez l’adresse privée et le code de l’agent Windows.");
        status.setTextSize(15);
        status.setTextColor(0xFF25364A);
        status.setPadding(0, dp(16), 0, dp(12));
        content.addView(status);

        refreshButton = button("Afficher l’état du PC");
        lockButton = button("Verrouiller la session Windows");
        notepadButton = button("Ouvrir le Bloc-notes");
        disconnectButton = button("Terminer la session");
        content.addView(refreshButton, matchWrap());
        content.addView(lockButton, matchWrap());
        content.addView(notepadButton, matchWrap());
        content.addView(disconnectButton, matchWrap());
        setActionsEnabled(false);
        refreshButton.setOnClickListener(v -> request("GET", "/api/info", null, "État du PC"));
        lockButton.setOnClickListener(v -> request("POST", "/api/action/lock", "{}", "Verrouillage"));
        notepadButton.setOnClickListener(v -> request("POST", "/api/action/notepad", "{}", "Bloc-notes"));
        disconnectButton.setOnClickListener(v -> disconnect());

        TextView footnote = new TextView(this);
        footnote.setText("Prototype : pas d’écran partagé, pas de clavier/souris à distance, pas de transfert de fichiers ni de terminal. Utilisez un réseau privé ou un VPN ; n’exposez pas le port sur Internet.");
        footnote.setTextSize(13);
        footnote.setTextColor(0xFF52657B);
        footnote.setPadding(0, dp(18), 0, dp(8));
        content.addView(footnote);

        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    private void connect() {
        String host = hostInput.getText().toString().trim();
        String code = codeInput.getText().toString().trim();
        if (host.isEmpty() || code.isEmpty()) {
            setStatus("Saisissez l’adresse de l’ordinateur et le code affiché par l’agent.");
            return;
        }
        if (!host.startsWith("http://") && !host.startsWith("https://")) host = "http://" + host;
        while (host.endsWith("/")) host = host.substring(0, host.length() - 1);
        final String target = host;
        setStatus("Demande envoyée. Confirmez-la sur l’ordinateur Windows.");
        executor.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("code", code);
                JSONObject response = new JSONObject(call(target + "/api/pair", "POST", null, body.toString(), 70000));
                token = response.getString("token");
                baseUrl = target;
                runOnUiThread(() -> {
                    setActionsEnabled(true);
                    status.setText("Connecté à " + baseUrl + " — session limitée à 30 minutes.");
                    codeInput.setText("");
                });
                loadInfo();
            } catch (Exception e) {
                setStatus("Connexion refusée ou impossible : " + safeMessage(e));
            }
        });
    }

    private void request(String method, String path, String body, String label) {
        if (token == null || baseUrl == null) return;
        setStatus(label + "…");
        executor.execute(() -> {
            try {
                String response = call(baseUrl + path, method, token, body, 10000);
                if ("/api/info".equals(path)) {
                    JSONObject info = new JSONObject(response);
                    String summary = "PC : " + info.optString("hostname", "inconnu")
                            + "\nSystème : " + info.optString("os", "?") + " / " + info.optString("arch", "?")
                            + "\nAgent actif depuis : " + info.optLong("uptime_seconds", 0) + " s";
                    setStatus(summary);
                } else {
                    setStatus(label + " : commande envoyée.");
                }
            } catch (Exception e) {
                setStatus(label + " — erreur : " + safeMessage(e));
            }
        });
    }

    private void loadInfo() {
        request("GET", "/api/info", null, "État du PC");
    }

    private void disconnect() {
        if (token == null || baseUrl == null) return;
        final String oldToken = token;
        final String oldUrl = baseUrl;
        token = null;
        baseUrl = null;
        setActionsEnabled(false);
        executor.execute(() -> {
            try { call(oldUrl + "/api/disconnect", "POST", oldToken, "{}", 5000); }
            catch (Exception ignored) { }
            setStatus("Session terminée.");
        });
    }

    private String call(String target, String method, String bearer, String body, int timeout) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(target).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(7000);
        connection.setReadTimeout(timeout);
        connection.setRequestProperty("Accept", "application/json");
        if (bearer != null) connection.setRequestProperty("Authorization", "Bearer " + bearer);
        if (body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 400 ? connection.getInputStream() : connection.getErrorStream();
        StringBuilder text = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) text.append(line);
            }
        }
        connection.disconnect();
        if (code < 200 || code >= 300) {
            String detail = "HTTP " + code;
            try { detail += " — " + new JSONObject(text.toString()).optString("error", ""); }
            catch (Exception ignored) { }
            throw new IllegalStateException(detail);
        }
        return text.toString();
    }

    private void setStatus(String text) {
        runOnUiThread(() -> status.setText(text));
    }

    private void setActionsEnabled(boolean enabled) {
        refreshButton.setEnabled(enabled);
        lockButton.setEnabled(enabled);
        notepadButton.setEnabled(enabled);
        disconnectButton.setEnabled(enabled);
    }

    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null ? e.getClass().getSimpleName() : message;
    }

    private TextView label(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(14);
        view.setTextColor(0xFF40536B);
        view.setPadding(0, dp(10), 0, dp(2));
        return view;
    }

    private Button button(String text) {
        Button view = new Button(this);
        view.setText(text);
        return view;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
