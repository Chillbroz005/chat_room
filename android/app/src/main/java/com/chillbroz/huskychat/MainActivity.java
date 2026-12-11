package com.chillbroz.huskychat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.window.OnBackInvokedDispatcher;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.DateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class MainActivity extends Activity {
    private static final int INK = 0xff172942;
    private static final int BLUE = 0xff215bb4;
    private static final int MUTED = 0xff526681;
    private static final int PAPER = 0xfff4f7fa;
    private static final int WHITE = Color.WHITE;
    private static final String ADULT_CONFIRMED = "adult_18_confirmed";
    private final ExecutorService requests = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private HuskyApi api;
    private PolicyDocuments policies;
    private LinearLayout root;
    private TextView status;
    private TextView roomCaption;
    private ScrollView thread;
    private LinearLayout messages;
    private EditText composer;
    private Button sendButton;
    private String username = "";
    private String roomId;
    private String rendered = "";
    private JSONObject currentThread;
    private boolean busy;
    private boolean refreshing;
    private boolean visible;
    private boolean destroyed;
    private int viewVersion;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (!visible || roomId == null) return;
            refreshChat();
            main.postDelayed(this, 5000);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        policies = new PolicyDocuments(this);
        if (Build.VERSION.SDK_INT >= 33) {
            setRecentsScreenshotEnabled(false);
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::navigateBack);
        }
        if (getPreferences(MODE_PRIVATE).getBoolean(ADULT_CONFIRMED, false)) startChat();
        else showAgeGate();
    }

    private void showAgeGate() {
        screen("Husky Chat Room", "Select your age group to continue");
        root.addView(button("Under 18", false, this::showAgeRestriction));
        root.addView(button("18 or older", false, () -> {
            getPreferences(MODE_PRIVATE).edit().putBoolean(ADULT_CONFIRMED, true).apply();
            startChat();
        }));
        root.addView(button("Privacy and safety", false, this::showPolicyMenu));
    }

    private void showAgeRestriction() {
        screen("Age requirement", "Husky Chat Room for Android is for people aged 18 or older.");
        root.addView(button("Close", true, this::finish));
        root.addView(button("Privacy and safety", false, this::showPolicyMenu));
    }

    private void startChat() {
        String host = getPreferences(MODE_PRIVATE).getString("host", BuildConfig.BACKEND_URL);
        if (host.isBlank()) showServer();
        else {
            screen("Husky Chat Room", "Connecting to your server");
            connect(host);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        scheduleRefresh();
    }

    @Override protected void onStop() {
        visible = false;
        main.removeCallbacks(refresh);
        super.onStop();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        main.removeCallbacksAndMessages(null);
        requests.shutdownNow();
        super.onDestroy();
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (Build.VERSION.SDK_INT < 33 && keyCode == KeyEvent.KEYCODE_BACK && event.isTracking() && !event.isCanceled()) {
            navigateBack();
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    private void navigateBack() {
        if (busy) return;
        if (roomId != null) showRooms();
        else if (!moveTaskToBack(false)) finish();
    }

    private void showServer() {
        screen("Connect to Husky", "Enter your chat server address");
        EditText url = field("https://your-server.pages.dev", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, 250);
        if (api != null) url.setText(api.host());
        root.addView(url);
        root.addView(button("Connect", true, () -> connect(value(url))));
        root.addView(button("Privacy and safety", false, this::showPolicyMenu));
    }

    private void connect(String host) {
        if (busy) return;
        final HuskyApi candidate;
        try {
            candidate = new HuskyApi(this, host);
        } catch (IllegalArgumentException error) {
            status.setText("Enter a valid HTTPS Husky server address.");
            return;
        }
        if (status == null) screen("Husky Chat Room", "Connecting to your server");
        run(() -> candidate.request("GET", "account", null), data -> {
            if (!data.has("account")) {
                status.setText("This address did not return a Husky account response.");
                root.addView(button("Server address", false, this::showServer));
                return;
            }
            api = candidate;
            getPreferences(MODE_PRIVATE).edit().putString("host", api.host()).apply();
            JSONObject account = data.optJSONObject("account");
            if (account == null) showAuth(false);
            else signedIn(account);
        }, error -> {
            status.setText(errorMessage(error));
            if (root.getChildCount() <= 3) root.addView(button("Server address", false, this::showServer));
        });
    }

    private void showAuth(boolean signup) {
        username = "";
        screen("Husky Chat Room", signup ? "Choose the username you’ll keep" : "Sign in to your rooms", true);
        EditText name = field(signup ? "Permanent username" : "Username or email", InputType.TYPE_CLASS_TEXT, signup ? 24 : 254);
        root.addView(name);
        EditText email = field("Email address", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 254);
        if (signup) root.addView(email);
        EditText password = field("Password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 128);
        root.addView(password);
        CheckBox acceptance = acceptanceBox();
        if (signup) {
            root.addView(button("Read terms and community rules", false, () -> showPolicy(PolicyDocuments.Page.TERMS)));
            root.addView(acceptance);
        }
        root.addView(button(signup ? "Create account" : "Sign in", true, () -> {
            if (signup && !acceptance.isChecked()) {
                status.setText("Accept the terms and community rules to create an account.");
                return;
            }
            String handle = value(name);
            if (signup && (!handle.matches("[A-Za-z0-9_]{3,24}") || value(email).isEmpty())) {
                status.setText("Enter an email and a username with 3–24 letters, numbers, or underscores.");
                return;
            }
            String secret = password.getText().toString();
            if (handle.isEmpty() || secret.isEmpty() || (signup && secret.length() < 8)) {
                status.setText(signup ? "Use a password with at least 8 characters." : "Enter your username or email and password.");
                return;
            }
            JSONObject body = json("username", handle, "email", value(email), "password", secret);
            run(() -> api.request("POST", signup ? "account/signup" : "account/login", body), data -> {
                JSONObject account = data.optJSONObject("account");
                if (account == null) status.setText("The server did not return an account.");
                else {
                    if (signup) savePolicyAcceptance(account.optString("username"));
                    signedIn(account);
                }
            }, this::showError);
        }));
        root.addView(button(signup ? "I already have an account" : "Create an account", false, () -> {
            if (!busy) showAuth(!signup);
        }));
        root.addView(button("Server address", false, () -> { if (!busy) showServer(); }));
        root.addView(button("Privacy and safety", false, this::showPolicyMenu));
    }

    private void signedIn(JSONObject account) {
        username = account.optString("username");
        if (policies.version().equals(getPreferences(MODE_PRIVATE).getString("terms:" + accountKey(), ""))) {
            showRooms();
        } else showPolicyAcceptance();
    }

    private String accountKey() {
        return accountKey(username);
    }

    private String accountKey(String handle) {
        return api.host() + "|" + handle.toLowerCase(Locale.ROOT);
    }

    private void savePolicyAcceptance(String handle) {
        getPreferences(MODE_PRIVATE).edit().putString("terms:" + accountKey(handle), policies.version()).apply();
    }

    private CheckBox acceptanceBox() {
        CheckBox box = new CheckBox(this);
        box.setText("I accept the terms and community rules.");
        box.setMinHeight(dp(48));
        return box;
    }

    private void showPolicyAcceptance() {
        screen("Review Husky’s rules", "Read and accept the terms before joining chat.");
        root.addView(button("Terms and community rules", false, () -> showPolicy(PolicyDocuments.Page.TERMS)));
        root.addView(button("Privacy policy", false, () -> showPolicy(PolicyDocuments.Page.PRIVACY)));
        CheckBox acceptance = acceptanceBox();
        root.addView(acceptance);
        root.addView(button("Continue to rooms", true, () -> {
            if (!acceptance.isChecked()) {
                status.setText("Accept the terms and community rules to continue.");
                return;
            }
            savePolicyAcceptance(username);
            showRooms();
        }));
        root.addView(button("Sign out", false, this::signOut));
    }

    private void showRooms() {
        roomId = null;
        currentThread = null;
        main.removeCallbacks(refresh);
        screen("Rooms", "Signed in as @" + username);
        LinearLayout actions = row();
        weighted(actions, button("Create room", true, () -> { if (!busy) roomForm(true, "", false); }));
        weighted(actions, button("Join by code", false, () -> { if (!busy) roomForm(false, "", false); }));
        root.addView(actions);
        root.addView(button("Settings", false, () -> { if (!busy) showSettings(); }));
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = column();
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        run(() -> api.request("GET", "rooms", null), data -> {
            JSONArray rooms = data.optJSONArray("rooms");
            if (rooms == null || rooms.length() == 0) {
                list.addView(label("No active rooms", 17, MUTED));
                return;
            }
            for (int i = 0; i < rooms.length(); i++) {
                JSONObject room = rooms.optJSONObject(i);
                if (room == null) continue;
                String code = room.optString("id");
                String name = room.optString("name", code);
                boolean locked = room.optBoolean("hasPassword");
                String detail = room.optInt("memberCount") + " members" + (locked ? "  ·  Password required" : "");
                list.addView(button(name + "\n" + detail, false, () -> {
                    if (busy) return;
                    if (locked) roomForm(false, code, true);
                    else join(code, "");
                }));
            }
        }, error -> {
            showError(error);
            list.addView(button("Retry", false, this::showRooms));
        });
    }

    private void roomForm(boolean creating, String existingCode, boolean locked) {
        screen(creating ? "Create room" : "Join room", creating ? "Choose when your room expires" : "Use the code from your invitation");
        EditText name = field(creating ? "Room name" : "Room code", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
            creating ? 48 : 12);
        name.setText(existingCode);
        root.addView(name);
        EditText password = field(locked ? "Room password" : "Room password (optional)",
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 128);
        root.addView(password);
        EditText expiry = field("Room lifetime in minutes", InputType.TYPE_CLASS_NUMBER, 5);
        expiry.setText("1440");
        if (creating) {
            root.addView(expiry);
            root.addView(label("1 minute to 30 days", 14, MUTED));
        }
        root.addView(button(creating ? "Create" : "Join", true, () -> {
            if (!creating) {
                join(value(name), password.getText().toString());
                return;
            }
            int minutes;
            try {
                minutes = Integer.parseInt(value(expiry));
            } catch (NumberFormatException ignored) {
                minutes = 0;
            }
            String pass = password.getText().toString();
            String title = value(name);
            if (title.isEmpty() || minutes < 1 || minutes > 43200 || (!pass.isEmpty() && pass.length() < 8)) {
                status.setText("Use a room name, a valid lifetime, and at least 8 characters for an optional password.");
                return;
            }
            JSONObject body = json("name", title, "creatorName", username, "password", pass, "expiresMinutes", minutes);
            run(() -> api.request("POST", "rooms", body), this::enterRoom, this::showError);
        }));
        root.addView(button("Back to rooms", false, () -> { if (!busy) showRooms(); }));
    }

    private void join(String rawCode, String password) {
        String code = rawCode.toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9]{6}")) {
            status.setText("Enter the six-character room code.");
            return;
        }
        run(() -> api.request("POST", "rooms/" + code + "/join",
            json("password", password, "displayName", username)), this::enterRoom, this::showError);
    }

    private void enterRoom(JSONObject data) {
        JSONObject room = data.optJSONObject("room");
        if (room == null || !room.optString("id").matches("[A-Z0-9]{6}")) {
            status.setText("The server did not return a valid room.");
            return;
        }
        roomId = room.optString("id");
        rendered = "";
        currentThread = null;
        screen(room.optString("name", roomId), "Room " + roomId);
        roomCaption = label("", 14, MUTED);
        root.addView(roomCaption);
        LinearLayout actions = row();
        weighted(actions, button("Rooms", false, () -> { if (!busy) showRooms(); }));
        weighted(actions, button("Share invite", false, this::shareInvite));
        root.addView(actions);
        thread = new ScrollView(this);
        thread.setFillViewport(true);
        messages = column();
        messages.setGravity(Gravity.BOTTOM);
        thread.addView(messages);
        root.addView(thread, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout input = row();
        composer = field("Message", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 255);
        input.addView(composer, new LinearLayout.LayoutParams(0, -2, 1));
        sendButton = button("Send", true, this::send);
        input.addView(sendButton);
        root.addView(input);
        scheduleRefresh();
    }

    private void scheduleRefresh() {
        main.removeCallbacks(refresh);
        if (visible && roomId != null) main.post(refresh);
    }

    private void refreshChat() {
        if (busy || refreshing || roomId == null) return;
        refreshing = true;
        String code = roomId;
        int version = viewVersion;
        requests.execute(() -> {
            try {
                JSONObject data = api.request("GET", "rooms/" + code, null);
                main.post(() -> {
                    refreshing = false;
                    if (!destroyed && viewVersion == version) displayThread(data);
                });
            } catch (Exception error) {
                main.post(() -> {
                    refreshing = false;
                    if (destroyed || viewVersion != version) return;
                    if (error instanceof HuskyApi.ApiException apiError && (apiError.status == 404 || apiError.status == 403)) {
                        showRooms();
                        showError(error);
                    } else showError(error);
                });
            }
        });
    }

    private void displayThread(JSONObject data) {
        JSONObject room = data.optJSONObject("room");
        if (room == null || data.optJSONObject("member") == null) {
            showRooms();
            status.setText("Join the room again to read its messages.");
            return;
        }
        status.setText("");
        currentThread = data;
        long expiresAt = room.optLong("expiresAt");
        roomCaption.setText(expiresAt > 0 ? "Expires " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(expiresAt)) : "");
        JSONArray entries = data.optJSONArray("messages");
        String snapshot = entries == null ? "[]" : entries.toString();
        if (snapshot.equals(rendered)) return;
        rendered = snapshot;
        boolean nearBottom = messages.getHeight() - thread.getHeight() - thread.getScrollY() < dp(80);
        int scrollPosition = thread.getScrollY();
        messages.removeAllViews();
        Set<String> blocked = blockedSenders();
        if (entries == null || entries.length() == 0) messages.addView(label("No messages yet", 15, MUTED));
        if (entries != null) {
            for (int i = 0; i < entries.length(); i++) {
                JSONObject message = entries.optJSONObject(i);
                if (message == null) continue;
                String kind = message.optString("kind", "text");
                if ("event".equals(kind)) {
                    TextView event = label(message.optString("text"), 13, MUTED);
                    event.setGravity(Gravity.CENTER);
                    messages.addView(event);
                    continue;
                }
                boolean mine = message.optBoolean("isMine");
                if (!mine && blocked.contains(message.optString("senderId"))) continue;
                LinearLayout bubble = column();
                bubble.setBackground(shape(mine ? 0xffdceafe : WHITE, 17));
                bubble.setPadding(dp(13), dp(7), dp(13), dp(6));
                bubble.setLayoutParams(bubbleLayout(mine));
                if (!mine) bubble.addView(label(message.optString("displayName", "Member"), 13, BLUE));
                TextView contents = label("text".equals(kind) ? message.optString("text") : ("gif".equals(kind) ? "GIF" : "Sticker"), 16, INK);
                contents.setTextIsSelectable(false);
                bubble.addView(contents);
                if (message.optLong("createdAt") > 0) {
                    TextView time = label(DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(message.optLong("createdAt"))), 11, MUTED);
                    time.setGravity(Gravity.END);
                    bubble.addView(time);
                }
                if (!mine) {
                    bubble.setOnClickListener(view -> showMessageActions(message));
                    bubble.setOnLongClickListener(view -> {
                        showMessageActions(message);
                        return true;
                    });
                }
                messages.addView(bubble);
            }
        }
        thread.post(() -> {
            if (nearBottom) thread.fullScroll(View.FOCUS_DOWN);
            else thread.scrollTo(0, scrollPosition);
        });
    }

    private Set<String> blockedSenders() {
        return getPreferences(MODE_PRIVATE).getStringSet("blocked:" + accountKey(), Set.of());
    }

    private void showMessageActions(JSONObject message) {
        String sender = message.optString("senderId");
        String code = roomId;
        String[] options = sender.isEmpty()
            ? new String[] {"Report message"}
            : new String[] {"Report message", "Block sender on this phone"};
        new AlertDialog.Builder(this).setTitle("Message actions").setItems(options, (dialog, choice) -> {
            if (choice == 0) {
                String details = "Room code: " + code + "\nMessage reference: " + message.optLong("id")
                    + "\nSender display name: " + message.optString("displayName").replaceAll("[\\r\\n]", " ")
                    + "\n\nDescribe what happened:\n";
                openSupportEmail("Husky message report", details);
            } else {
                Set<String> updated = new HashSet<>(blockedSenders());
                updated.add(sender);
                getPreferences(MODE_PRIVATE).edit().putStringSet("blocked:" + accountKey(), updated).apply();
                if (currentThread != null) {
                    rendered = "";
                    displayThread(currentThread);
                }
                status.setText("Sender blocked on this phone.");
            }
        }).setNegativeButton("Cancel", null).show();
    }

    private void shareInvite() {
        if (roomId == null) return;
        String invitation = "Join Husky room " + roomId + "\n" + api.host() + "/?room=" + roomId;
        Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, invitation);
        startActivity(Intent.createChooser(share, "Share room invite"));
    }

    private void send() {
        if (busy || roomId == null) return;
        String text = value(composer);
        if (text.isEmpty()) return;
        String code = roomId;
        EditText activeComposer = composer;
        sendButton.setEnabled(false);
        run(() -> api.request("POST", "rooms/" + code + "/messages", json("text", text, "kind", "text")), data -> {
            if (value(activeComposer).equals(text)) activeComposer.setText("");
            sendButton.setEnabled(true);
            scheduleRefresh();
        }, error -> {
            sendButton.setEnabled(true);
            showError(error);
        });
    }

    private void showSettings() {
        screen("Settings", "@" + username + "  ·  Permanent username");
        root.addView(label("Android chat screens block standard screen capture. Shared invites contain the room code and link.", 15, MUTED));
        root.addView(button("Privacy and safety", false, this::showPolicyMenu));
        root.addView(button("About Husky", false, () ->
            new AlertDialog.Builder(this).setTitle("Husky Chat Room")
                .setMessage("Version " + BuildConfig.VERSION_NAME).setPositiveButton("Close", null).show()));
        root.addView(button("Sign out", false, this::signOut));
        root.addView(button("Back to rooms", false, () -> { if (!busy) showRooms(); }));
    }

    private void signOut() {
        run(() -> {
            JSONObject response = api.request("POST", "account/logout", json());
            api.forgetSession();
            return response;
        }, data -> showAuth(false), this::showError);
    }

    private void showPolicyMenu() {
        LinearLayout links = column();
        links.setPadding(dp(18), dp(8), dp(18), dp(12));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(links);
        AlertDialog menu = new AlertDialog.Builder(this).setTitle("Privacy and safety")
            .setView(scroll).setNegativeButton("Close", null).create();
        for (PolicyDocuments.Page page : PolicyDocuments.Page.values()) {
            links.addView(button(page.label, false, () -> showPolicy(page)));
        }
        if (!username.isBlank() && !blockedSenders().isEmpty()) {
            links.addView(button("Clear blocked senders on this phone", false, () ->
                new AlertDialog.Builder(this).setTitle("Unblock all senders?")
                    .setMessage("Their messages can appear in chat again on this phone.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Unblock all", (dialog, which) -> {
                        getPreferences(MODE_PRIVATE).edit().remove("blocked:" + accountKey()).apply();
                        menu.dismiss();
                        status.setText("Blocked sender list cleared.");
                    }).show()));
        }
        menu.show();
    }

    private void showPolicy(PolicyDocuments.Page page) {
        ScrollView scroll = new ScrollView(this);
        TextView text = label("", 16, INK);
        text.setPadding(dp(20), dp(12), dp(20), dp(14));
        scroll.addView(text);
        String action = page == PolicyDocuments.Page.DELETION ? "Email deletion request" : "Email support";
        AlertDialog policy = new AlertDialog.Builder(this).setTitle(page.label).setView(scroll)
            .setNegativeButton("Close", null).setPositiveButton(action, (dialog, which) -> {
                String details = page == PolicyDocuments.Page.DELETION && !username.isBlank()
                    ? "Husky username: @" + username + "\n\nPlease delete my Husky account and associated data."
                    : "";
                openSupportEmail(page.emailSubject, details);
            }).create();
        try {
            var content = new SpannableStringBuilder(policies.body(page));
            for (URLSpan link : content.getSpans(0, content.length(), URLSpan.class)) {
                content.setSpan(new ClickableSpan() {
                    @Override public void onClick(View view) {
                        openPolicyLink(policy, link.getURL());
                    }
                }, content.getSpanStart(link), content.getSpanEnd(link), content.getSpanFlags(link));
                content.removeSpan(link);
            }
            text.setText(content);
            text.setMovementMethod(LinkMovementMethod.getInstance());
        } catch (java.io.IOException error) {
            text.setText("This policy could not be opened. Contact " + policies.supportEmail() + " for a copy.");
        }
        policy.show();
    }

    private void openPolicyLink(AlertDialog parent, String target) {
        for (PolicyDocuments.Page page : PolicyDocuments.Page.values()) {
            if (!page.asset.equals(target)) continue;
            parent.dismiss();
            showPolicy(page);
            return;
        }
        Uri link = Uri.parse(target);
        if (!"https".equalsIgnoreCase(link.getScheme())) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, link));
        } catch (ActivityNotFoundException error) {
            new AlertDialog.Builder(this).setTitle("Open in a browser").setMessage(target)
                .setPositiveButton("Close", null).show();
        }
    }

    private void openSupportEmail(String subject, String details) {
        Uri email = Uri.parse("mailto:" + policies.supportEmail() + "?subject=" + Uri.encode(subject)
            + (details.isEmpty() ? "" : "&body=" + Uri.encode(details)));
        try {
            startActivity(new Intent(Intent.ACTION_SENDTO, email));
        } catch (ActivityNotFoundException error) {
            new AlertDialog.Builder(this).setTitle(policies.supportName())
                .setMessage("Email " + policies.supportEmail() + ".\nSubject: " + subject)
                .setPositiveButton("Close", null).show();
        }
    }

    private void screen(String title, String detail) {
        screen(title, detail, false);
    }

    private void screen(String title, String detail, boolean scrollable) {
        viewVersion++;
        View focus = getCurrentFocus();
        if (focus != null) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(), 0);
            focus.clearFocus();
        }
        root = column();
        View container = root;
        if (scrollable) {
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(true);
            scroll.addView(root);
            container = scroll;
        }
        container.setBackgroundColor(PAPER);
        root.setFocusableInTouchMode(true);
        container.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            var keyboard = insets.getInsets(WindowInsets.Type.ime());
            view.setPadding(dp(18) + bars.left, dp(12) + bars.top, dp(18) + bars.right,
                dp(10) + Math.max(bars.bottom, keyboard.bottom));
            return WindowInsets.CONSUMED;
        });
        TextView heading = label(title, 30, INK);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heading.setAccessibilityHeading(true);
        root.addView(heading);
        root.addView(label(detail, 15, MUTED));
        status = label("", 14, 0xff96262f);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        setContentView(container);
        root.requestFocus();
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private void weighted(LinearLayout parent, View view) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.rightMargin = dp(6);
        parent.addView(view, params);
    }

    private LinearLayout.LayoutParams bubbleLayout(boolean mine) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.gravity = mine ? Gravity.END : Gravity.START;
        params.setMargins(mine ? dp(36) : 0, dp(3), mine ? 0 : dp(36), dp(3));
        return params;
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setPadding(0, dp(2), 0, dp(2));
        return view;
    }

    private EditText field(String hint, int kind, int maxLength) {
        EditText view = new EditText(this);
        view.setHint(hint);
        view.setInputType(kind);
        view.setSingleLine();
        view.setSaveEnabled(false);
        view.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        view.setFilters(new InputFilter[] {new InputFilter.LengthFilter(maxLength)});
        view.setTextColor(INK);
        view.setHintTextColor(MUTED);
        view.setTextSize(16);
        view.setPadding(dp(13), dp(7), dp(13), dp(7));
        view.setMinHeight(dp(50));
        view.setBackground(shape(WHITE, 13));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(7);
        view.setLayoutParams(params);
        return view;
    }

    private Button button(String label, boolean primary, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setMinHeight(dp(50));
        button.setTextColor(primary ? WHITE : BLUE);
        button.setBackgroundTintList(ColorStateList.valueOf(primary ? BLUE : 0xffe3ebf8));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static String value(EditText field) {
        return field.getText().toString().trim();
    }

    private static JSONObject json(Object... pairs) {
        JSONObject body = new JSONObject();
        try {
            for (int i = 0; i < pairs.length; i += 2) body.put((String) pairs[i], pairs[i + 1]);
        } catch (JSONException error) {
            throw new IllegalArgumentException("Invalid request fields", error);
        }
        return body;
    }

    private String errorMessage(Exception error) {
        if (error instanceof HuskyApi.ApiException || error.getClass() == java.io.IOException.class) return error.getMessage();
        return "Couldn’t reach Husky. Check your connection and server address.";
    }

    private void showError(Exception error) {
        status.setText(errorMessage(error));
    }

    private interface Request { JSONObject execute() throws Exception; }

    private void run(Request request, Consumer<JSONObject> success, Consumer<Exception> failure) {
        if (busy || destroyed) return;
        int version = viewVersion;
        busy = true;
        status.setText("Working…");
        requests.execute(() -> {
            try {
                JSONObject data = request.execute();
                main.post(() -> {
                    busy = false;
                    if (destroyed || viewVersion != version) return;
                    status.setText("");
                    success.accept(data);
                });
            } catch (Exception error) {
                main.post(() -> {
                    busy = false;
                    if (!destroyed && viewVersion == version) failure.accept(error);
                });
            }
        });
    }
}
