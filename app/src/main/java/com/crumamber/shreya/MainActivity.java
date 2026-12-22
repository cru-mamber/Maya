package com.crumamber.shreya;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int REQUEST_AUDIO = 12;
    private static final int REQUEST_CONTACTS = 13;
    private static final int REQUEST_COMMAND_FILE = 14;
    private static final String PREFS = "shreya_settings";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, String> aliases = new HashMap<>();
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean speechReady;
    private boolean listening;
    private boolean appVisible;
    private boolean awaitingCommand;
    private boolean speaking;
    private String languageMode = "English";
    private String pendingContact;
    private TextView statusView;
    private TextView heardView;
    private TextView responseView;
    private TextView modelView;
    private AvatarView avatarView;
    private Button listenButton;
    private Button[] languageButtons;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(255, 245, 248));
        getWindow().setNavigationBarColor(Color.rgb(255, 245, 248));
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        languageMode = prefs.getString("language", "English");
        readAliases(prefs.getString("aliases", "{}"));
        buildInterface();
        initializeSpeech();
        refreshLanguageButtons();

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            setListening(true);
        } else {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_AUDIO);
        }
    }

    private void buildInterface() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(255, 245, 248));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), dp(18), dp(22), dp(28));
        scroll.addView(page);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView brand = text("shreya", 27, 0xff633b50, true);
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView badge = text("OFFLINE • ON DEVICE", 10, 0xffa44972, true);
        badge.setPadding(dp(12), dp(8), dp(12), dp(8));
        badge.setBackground(roundRect(0xffffe5ef, dp(20)));
        header.addView(badge);
        page.addView(header);

        TextView greeting = text("Your voice, your way.", 24, 0xff392a35, true);
        LinearLayout.LayoutParams greetingParams = params(-1, -2);
        greetingParams.topMargin = dp(22);
        page.addView(greeting, greetingParams);
        TextView subtitle = text("Say “Hey Maya” to wake me. I’m listening while this app is open.", 14, 0xff806d79, false);
        subtitle.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams subtitleParams = params(-1, -2);
        subtitleParams.topMargin = dp(6);
        page.addView(subtitle, subtitleParams);

        FrameLayout avatarCard = new FrameLayout(this);
        avatarCard.setBackground(roundRect(0xffffeaf1, dp(28)));
        avatarView = new AvatarView(this);
        FrameLayout.LayoutParams avatarParams = new FrameLayout.LayoutParams(dp(192), dp(192), Gravity.CENTER);
        avatarCard.addView(avatarView, avatarParams);
        TextView helloBadge = text("♡  here for you", 12, 0xff8b5270, true);
        helloBadge.setPadding(dp(12), dp(8), dp(12), dp(8));
        helloBadge.setBackground(roundRect(0xffffffff, dp(18)));
        FrameLayout.LayoutParams helloParams = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        helloParams.bottomMargin = dp(14);
        avatarCard.addView(helloBadge, helloParams);
        LinearLayout.LayoutParams cardParams = params(-1, dp(224));
        cardParams.topMargin = dp(20);
        page.addView(avatarCard, cardParams);

        statusView = text("Starting voice assistant…", 14, 0xff765a69, true);
        statusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams = params(-1, -2);
        statusParams.topMargin = dp(16);
        page.addView(statusView, statusParams);

        listenButton = new Button(this);
        listenButton.setText("  Pause listening");
        listenButton.setAllCaps(false);
        listenButton.setTextSize(16);
        listenButton.setTextColor(Color.WHITE);
        listenButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        listenButton.setBackground(roundRect(0xffdb5c91, dp(18)));
        listenButton.setOnClickListener(v -> {
            if (listening) {
                setListening(false);
                speak("Listening paused.");
            } else {
                setListening(true);
            }
        });
        LinearLayout.LayoutParams listenParams = params(-1, dp(56));
        listenParams.topMargin = dp(12);
        page.addView(listenButton, listenParams);

        LinearLayout languageRow = new LinearLayout(this);
        languageRow.setGravity(Gravity.CENTER);
        languageRow.setOrientation(LinearLayout.HORIZONTAL);
        languageButtons = new Button[3];
        String[] languages = {"English", "हिन्दी", "Hinglish"};
        String[] modes = {"English", "Hindi", "Hinglish"};
        for (int i = 0; i < modes.length; i++) {
            final String mode = modes[i];
            Button button = new Button(this);
            button.setText(languages[i]);
            button.setTextSize(13);
            button.setAllCaps(false);
            button.setMinWidth(0);
            button.setPadding(dp(8), 0, dp(8), 0);
            button.setOnClickListener(v -> selectLanguage(mode));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1);
            lp.setMargins(dp(3), 0, dp(3), 0);
            languageRow.addView(button, lp);
            languageButtons[i] = button;
        }
        LinearLayout.LayoutParams languageParams = params(-1, dp(48));
        languageParams.topMargin = dp(14);
        page.addView(languageRow, languageParams);

        LinearLayout transcriptCard = new LinearLayout(this);
        transcriptCard.setOrientation(LinearLayout.VERTICAL);
        transcriptCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        transcriptCard.setBackground(roundRect(Color.WHITE, dp(20)));
        TextView heardLabel = text("I HEARD", 10, 0xffb36b89, true);
        heardCardText(transcriptCard, heardLabel);
        heardView = text("Try “open settings” or “what time is it?”", 14, 0xff6b5663, false);
        heardView.setMinHeight(dp(24));
        transcriptCard.addView(heardView);
        TextView answerLabel = text("SHREYA", 10, 0xffb36b89, true);
        LinearLayout.LayoutParams answerLabelParams = params(-1, -2);
        answerLabelParams.topMargin = dp(14);
        transcriptCard.addView(answerLabel, answerLabelParams);
        responseView = text("Your commands stay on this device.", 14, 0xff6b5663, false);
        LinearLayout.LayoutParams responseParams = params(-1, -2);
        responseParams.topMargin = dp(3);
        transcriptCard.addView(responseView, responseParams);
        LinearLayout.LayoutParams transcriptParams = params(-1, -2);
        transcriptParams.topMargin = dp(16);
        page.addView(transcriptCard, transcriptParams);

        TextView toolsTitle = text("Make it yours", 17, 0xff392a35, true);
        LinearLayout.LayoutParams toolsTitleParams = params(-1, -2);
        toolsTitleParams.topMargin = dp(20);
        page.addView(toolsTitle, toolsTitleParams);

        Button importButton = new Button(this);
        importButton.setText("＋  Import offline command aliases");
        importButton.setAllCaps(false);
        importButton.setTextSize(14);
        importButton.setTextColor(0xff8f4565);
        importButton.setBackground(roundRect(0xffffe5ef, dp(16)));
        importButton.setOnClickListener(v -> chooseCommandFile());
        LinearLayout.LayoutParams importParams = params(-1, dp(52));
        importParams.topMargin = dp(10);
        page.addView(importButton, importParams);
        modelView = text("No custom command file selected", 12, 0xff8b7782, false);
        LinearLayout.LayoutParams modelParams = params(-1, -2);
        modelParams.topMargin = dp(7);
        page.addView(modelView, modelParams);

        TextView footnote = text("Voice availability and offline language packs depend on your Android device. Calls open your dialer for confirmation.", 12, 0xff8b7782, false);
        footnote.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams footnoteParams = params(-1, -2);
        footnoteParams.topMargin = dp(17);
        page.addView(footnote, footnoteParams);

        setContentView(scroll);
        String selectedFile = getSharedPreferences(PREFS, MODE_PRIVATE).getString("file_name", "");
        if (!selectedFile.isEmpty()) modelView.setText("Aliases loaded from " + selectedFile);
    }

    private void heardCardText(LinearLayout card, TextView label) {
        card.addView(label);
    }

    private void initializeSpeech() {
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
                    ? SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
                    : SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {
                    status("Listening · say “Hey Maya”");
                }
                @Override public void onBeginningOfSpeech() {
                    status(awaitingCommand ? "I’m listening to your command…" : "I heard you — listening…");
                }
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onError(int error) {
                    if (!listening) return;
                    status(error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                            ? "Microphone permission is needed to listen."
                            : "Still here — try speaking again.");
                    if (appVisible && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        handler.postDelayed(MainActivity.this::startRecognition, 850);
                    }
                }
                @Override public void onResults(Bundle results) {
                    ArrayList<String> choices = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (choices != null && !choices.isEmpty()) onRecognized(choices.get(0));
                    else if (listening) handler.postDelayed(MainActivity.this::startRecognition, 350);
                }
                @Override public void onPartialResults(Bundle partialResults) {}
                @Override public void onEvent(int eventType, Bundle params) {}
            });
        }
        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                speechReady = true;
                configureVoice();
                if (statusView != null && listening) status("Listening · say “Hey Maya”");
            }
        });
    }

    private void configureVoice() {
        if (tts == null) return;
        Locale locale = localeForMode();
        int result = tts.setLanguage(locale);
        tts.setPitch(1.08f);
        tts.setSpeechRate(0.98f);
        if (Build.VERSION.SDK_INT >= 21 && result >= TextToSpeech.LANG_AVAILABLE) {
            android.speech.tts.Voice femaleVoice = null;
            for (android.speech.tts.Voice voice : tts.getVoices()) {
                if (voice.getLocale().getLanguage().equals(locale.getLanguage())
                        && voice.getName().toLowerCase(Locale.ROOT).contains("female")
                        && !voice.isNetworkConnectionRequired()) {
                    femaleVoice = voice;
                    break;
                }
            }
            if (femaleVoice != null) tts.setVoice(femaleVoice);
        }
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) {
                runOnUiThread(() -> {
                    speaking = true;
                    if (avatarView != null) avatarView.invalidate();
                });
            }
            @Override public void onDone(String utteranceId) {
                runOnUiThread(() -> {
                    speaking = false;
                    if (avatarView != null) avatarView.invalidate();
                    if (listening) handler.postDelayed(MainActivity.this::startRecognition, 300);
                });
            }
            @Override public void onError(String utteranceId) {
                runOnUiThread(() -> {
                    speaking = false;
                    if (avatarView != null) avatarView.invalidate();
                    if (listening) handler.postDelayed(MainActivity.this::startRecognition, 300);
                });
            }
        });
    }

    private void selectLanguage(String mode) {
        languageMode = mode;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("language", mode).apply();
        configureVoice();
        refreshLanguageButtons();
        heardView.setText("Language set to " + mode + ".");
    }

    private void refreshLanguageButtons() {
        if (languageButtons == null) return;
        String[] modes = {"English", "Hindi", "Hinglish"};
        for (int i = 0; i < modes.length; i++) {
            languageButtons[i].setTextColor(modes[i].equals(languageMode) ? Color.WHITE : 0xff82536a);
            languageButtons[i].setBackground(roundRect(
                    modes[i].equals(languageMode) ? 0xffdb5c91 : 0xffffe5ef, dp(14)));
        }
    }

    private Locale localeForMode() {
        return languageMode.equals("English") ? Locale.forLanguageTag("en-IN") : Locale.forLanguageTag("hi-IN");
    }

    private void setListening(boolean enabled) {
        listening = enabled;
        awaitingCommand = false;
        if (listenButton != null) listenButton.setText(enabled ? "  Pause listening" : "  Start listening");
        if (!enabled) {
            if (recognizer != null) recognizer.cancel();
            status("Listening paused · tap when you’re ready");
        } else if (recognizer == null) {
            status("Speech recognition isn’t available on this device.");
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startRecognition();
        } else {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_AUDIO);
        }
    }

    private void startRecognition() {
        if (!listening || !appVisible || recognizer == null || isFinishing()) return;
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeForMode().toLanguageTag());
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeForMode().toLanguageTag());
            intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4);
            recognizer.startListening(intent);
        } catch (RuntimeException error) {
            status("Couldn’t start listening. Tap to try again.");
        }
    }

    private void onRecognized(String spoken) {
        String phrase = spoken == null ? "" : spoken.trim();
        heardView.setText(phrase.isEmpty() ? "I didn’t catch that." : phrase);
        String normalized = phrase.toLowerCase(Locale.ROOT);
        String wake = "hey maya";
        int wakeIndex = normalized.indexOf(wake);

        if (!awaitingCommand && wakeIndex < 0) {
            startRecognition();
            return;
        }
        if (wakeIndex >= 0) {
            String command = phrase.substring(wakeIndex + wake.length()).trim();
            if (command.isEmpty()) {
                awaitingCommand = true;
                speak("Yes? What can I do for you?");
                return;
            }
            awaitingCommand = false;
            executeCommand(command);
            return;
        }
        awaitingCommand = false;
        executeCommand(phrase);
    }

    private void executeCommand(String phrase) {
        String command = phrase.toLowerCase(Locale.ROOT).trim();
        String destination = null;
        for (Map.Entry<String, String> entry : aliases.entrySet()) {
            if (command.equals(entry.getKey()) || command.contains(entry.getKey())) {
                destination = entry.getValue();
                break;
            }
        }
        if (destination != null) {
            runDestination(destination);
            return;
        }
        if (containsAny(command, "time", "समय", "kitne baje", "कितने बजे")) {
            String now = new java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(new java.util.Date());
            response(localize("It’s " + now + ".", "अभी समय है " + now + ".", "Abhi time hai " + now + "."));
            return;
        }
        if (containsAny(command, "help", "what can you do", "मदद", "kya kar sakti")) {
            response(localize(
                    "I can open apps and settings, tell the time, and help you dial a contact. Try “open camera” or “call Mom”.",
                    "मैं ऐप्स और सेटिंग खोल सकती हूँ, समय बता सकती हूँ और संपर्क डायलर खोल सकती हूँ।",
                    "Main apps aur settings khol sakti hoon, time bata sakti hoon, aur contact dial karwa sakti hoon."));
            return;
        }
        if (containsAny(command, "settings", "सेटिंग")) {
            openSettings();
            return;
        }
        String callName = extractContact(command);
        if (callName != null) {
            dialContact(callName);
            return;
        }
        String appName = extractAppName(command);
        if (appName != null) {
            openAppByName(appName);
            return;
        }
        response(localize(
                "I didn’t find an offline command for that. Try “open settings”, “open camera”, or “what time is it?”",
                "यह ऑफलाइन कमांड नहीं मिली। “सेटिंग खोलो” या “समय बताओ” कहकर देखें।",
                "Yeh offline command nahi mili. “Settings kholo” ya “time batao” bolkar dekhein."));
    }

    private String localize(String english, String hindi, String hinglish) {
        if (languageMode.equals("Hindi")) return hindi;
        if (languageMode.equals("Hinglish")) return hinglish;
        return english;
    }

    private boolean containsAny(String text, String... values) {
        for (String value : values) if (text.contains(value)) return true;
        return false;
    }

    private String extractContact(String command) {
        String[] starters = {"call ", "phone ", "dial ", "कॉल ", "फोन ", "मुझे कॉल करो ", "call karo "};
        for (String starter : starters) {
            int index = command.indexOf(starter);
            if (index >= 0) {
                String name = command.substring(index + starter.length()).trim();
                if (name.endsWith(" please")) name = name.substring(0, name.length() - 7).trim();
                if (name.endsWith(" करो")) name = name.substring(0, name.length() - 4).trim();
                return name.isEmpty() ? null : name;
            }
        }
        return null;
    }

    private String extractAppName(String command) {
        String[] starters = {"open ", "launch ", "खोलो ", "खोल ", "chalao "};
        for (String starter : starters) {
            int index = command.indexOf(starter);
            if (index >= 0) {
                String name = command.substring(index + starter.length()).trim();
                if (name.startsWith("the ")) name = name.substring(4);
                return name;
            }
        }
        return null;
    }

    private void runDestination(String destination) {
        String value = destination.trim();
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.equals("settings")) openSettings();
        else if (lower.equals("time")) executeCommand("time");
        else if (lower.equals("help")) executeCommand("help");
        else if (lower.startsWith("call:")) dialContact(value.substring(5).trim());
        else if (lower.startsWith("open:")) openPackage(value.substring(5).trim());
        else if (lower.startsWith("app:")) openAppByName(value.substring(4).trim());
        else response("That alias has an unsupported destination.");
    }

    private void openSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
            response(localize("Opening your settings.", "सेटिंग खोल रही हूँ।", "Settings khol rahi hoon."));
        } catch (ActivityNotFoundException exception) {
            response(localize("Settings couldn’t be opened on this device.",
                    "इस डिवाइस पर सेटिंग नहीं खुल सकी।", "Is device par settings nahi khul saki."));
        }
    }

    private void openPackage(String packageName) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
        if (launch == null) response("I couldn’t find that app.");
        else {
            startActivity(launch);
            response("Opening the app.");
        }
    }

    private void openAppByName(String name) {
        String query = name.toLowerCase(Locale.ROOT).trim();
        Intent main = new Intent(Intent.ACTION_MAIN, null);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        android.content.pm.ResolveInfo match = null;
        for (android.content.pm.ResolveInfo info : getPackageManager().queryIntentActivities(main, 0)) {
            CharSequence label = info.loadLabel(getPackageManager());
            if (label != null && label.toString().toLowerCase(Locale.ROOT).contains(query)) {
                match = info;
                break;
            }
        }
        if (match == null) {
            response("I couldn’t find an app named " + name + ".");
            return;
        }
        Intent launch = new Intent(Intent.ACTION_MAIN);
        launch.addCategory(Intent.CATEGORY_LAUNCHER);
        launch.setClassName(match.activityInfo.packageName, match.activityInfo.name);
        startActivity(launch);
        response("Opening " + match.loadLabel(getPackageManager()) + ".");
    }

    private void dialContact(String name) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            pendingContact = name;
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQUEST_CONTACTS);
            return;
        }
        String number = null;
        try (android.database.Cursor cursor = getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER},
                null, null, null)) {
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    String contact = cursor.getString(0);
                    if (contact != null && contact.toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT))) {
                        number = cursor.getString(1);
                        break;
                    }
                }
            }
        } catch (SecurityException exception) {
            response("I don’t have permission to read contacts.");
            return;
        }
        if (number == null) {
            response(localize("I couldn’t find " + name + " in your contacts.",
                    "आपके कॉन्टैक्ट्स में " + name + " नहीं मिला।",
                    "Contacts mein " + name + " nahi mila."));
            return;
        }
        Intent dial = new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null));
        startActivity(dial);
        response(localize("Opening the dialer for " + name + ". Please confirm the call there.",
                name + " के लिए डायलर खोल रही हूँ। कृपया वहीं कॉल की पुष्टि करें।",
                name + " ke liye dialer khol rahi hoon. Wahan call confirm karein."));
    }

    private void chooseCommandFile() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain"});
        startActivityForResult(picker, REQUEST_COMMAND_FILE);
    }

    private void importCommandFile(Uri uri) {
        try (InputStream input = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) throw new IllegalArgumentException("The selected file could not be opened.");
            byte[] buffer = new byte[4096];
            int count;
            int total = 0;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > 256 * 1024) throw new IllegalArgumentException("Command files must be smaller than 256 KB.");
                output.write(buffer, 0, count);
            }
            JSONObject file = new JSONObject(output.toString("UTF-8"));
            JSONObject triggers = file.getJSONObject("triggers");
            Map<String, String> imported = new HashMap<>();
            java.util.Iterator<String> keys = triggers.keys();
            while (keys.hasNext()) {
                String originalTrigger = keys.next();
                String trigger = originalTrigger.trim().toLowerCase(Locale.ROOT);
                String action = triggers.getString(originalTrigger).trim();
                if (!trigger.isEmpty() && !action.isEmpty()) imported.put(trigger, action);
            }
            if (imported.isEmpty()) throw new IllegalArgumentException("No command aliases were found.");
            aliases.putAll(imported);
            String name = queryDisplayName(uri);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString("aliases", new JSONObject(aliases).toString())
                    .putString("file_name", name)
                    .apply();
            modelView.setText(imported.size() + " offline aliases loaded from " + name);
            response("Your offline command aliases are ready.");
        } catch (Exception exception) {
            Toast.makeText(this, "Couldn’t import file: " + exception.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String queryDisplayName(Uri uri) {
        try (android.database.Cursor cursor = getContentResolver().query(
                uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) return cursor.getString(0);
        }
        return "command file";
    }

    private void readAliases(String json) {
        try {
            JSONObject object = new JSONObject(json);
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                aliases.put(key.toLowerCase(Locale.ROOT), object.getString(key));
            }
        } catch (Exception ignored) {
            aliases.clear();
        }
    }

    private void response(String answer) {
        if (responseView != null) responseView.setText(answer);
        speak(answer);
    }

    private void speak(String message) {
        if (speechReady && tts != null) tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "shreya-" + System.nanoTime());
        else if (listening) handler.postDelayed(this::startRecognition, 350);
    }

    private void status(String message) {
        if (statusView != null) statusView.setText(message);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return view;
    }

    private LinearLayout.LayoutParams params(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    private android.graphics.drawable.GradientDrawable roundRect(int color, int radius) {
        android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_COMMAND_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            importCommandFile(data.getData());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        appVisible = true;
        if (listening) handler.postDelayed(this::startRecognition, 300);
    }

    @Override
    protected void onPause() {
        appVisible = false;
        if (recognizer != null && listening) recognizer.cancel();
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == REQUEST_AUDIO) {
            if (granted) setListening(true);
            else status("Microphone access is off · tap Start listening to try again");
        } else if (requestCode == REQUEST_CONTACTS) {
            String contact = pendingContact;
            pendingContact = null;
            if (granted && contact != null) dialContact(contact);
            else response("Contact access was not granted.");
        }
    }

    @Override
    protected void onDestroy() {
        listening = false;
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) {
            recognizer.cancel();
            recognizer.destroy();
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }

    private final class AvatarView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Handler animationHandler = new Handler(Looper.getMainLooper());
        private float phase;

        AvatarView(Activity context) {
            super(context);
        }

        private void animateAvatar() {
            phase += 0.06f;
            invalidate();
            animationHandler.postDelayed(this::animateAvatar, 45);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            animateAvatar();
        }

        @Override
        protected void onDetachedFromWindow() {
            animationHandler.removeCallbacksAndMessages(null);
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float scale = Math.min(getWidth(), getHeight()) / 200f;
            canvas.save();
            canvas.scale(scale, scale, getWidth() / 2f, getHeight() / 2f);
            float bob = (float) Math.sin(phase) * 4f;
            float mouth = speaking ? 7f + Math.abs((float) Math.sin(phase * 3)) * 7f : 3f;

            paint.setShader(new LinearGradient(46, 54, 154, 168, 0xffffd3e4, 0xffffa9c9, Shader.TileMode.CLAMP));
            canvas.drawCircle(100, 104 + bob, 75, paint);
            paint.setShader(null);

            paint.setColor(0xff684053);
            canvas.drawOval(56, 25 + bob, 144, 108 + bob, paint);
            paint.setColor(0xffffd7bd);
            canvas.drawOval(62, 42 + bob, 138, 123 + bob, paint);

            paint.setColor(0xff684053);
            Path hair = new Path();
            hair.moveTo(61, 70 + bob);
            hair.quadTo(56, 31 + bob, 96, 31 + bob);
            hair.quadTo(137, 23 + bob, 141, 65 + bob);
            hair.quadTo(123, 49 + bob, 107, 49 + bob);
            hair.quadTo(84, 49 + bob, 61, 70 + bob);
            canvas.drawPath(hair, paint);
            canvas.drawOval(54, 55 + bob, 70, 133 + bob, paint);
            canvas.drawOval(132, 55 + bob, 148, 133 + bob, paint);

            paint.setColor(0xff49313c);
            canvas.drawCircle(84, 82 + bob, 3, paint);
            canvas.drawCircle(116, 82 + bob, 3, paint);
            paint.setColor(0xffe99cad);
            canvas.drawCircle(75, 94 + bob, 8, paint);
            canvas.drawCircle(125, 94 + bob, 8, paint);
            paint.setColor(0xffb94f76);
            canvas.drawOval(92, 99 + bob, 108, 99 + bob + mouth, paint);

            paint.setColor(0xffdb5c91);
            Path dress = new Path();
            dress.moveTo(63, 138 + bob);
            dress.quadTo(100, 124 + bob, 137, 138 + bob);
            dress.lineTo(158, 185 + bob);
            dress.quadTo(100, 199 + bob, 42, 185 + bob);
            dress.close();
            canvas.drawPath(dress, paint);
            paint.setColor(0xffffffff);
            canvas.drawCircle(100, 147 + bob, 3, paint);
            canvas.drawCircle(100, 161 + bob, 3, paint);

            paint.setColor(0xfffffff0);
            paint.setTextSize(16);
            canvas.drawText("✦", 27, 85 + bob, paint);
            canvas.drawText("✧", 151, 112 + bob, paint);
            canvas.restore();
        }
    }
}
