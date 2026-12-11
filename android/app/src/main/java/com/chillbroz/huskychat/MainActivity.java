package com.chillbroz.huskychat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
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
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.TextWatcher;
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
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

public final class MainActivity extends Activity {
    private static final int WA_TEAL = 0xff008069;
    private static final int WA_TEAL_DARK = 0xff006b58;
    private static final int WA_TEAL_LIGHT = 0xffe7f8f0;
    private static final int WA_WALLPAPER = 0xffefeae2;
    private static final int WA_OUTGOING = 0xffd9fdd3;
    private static final int WA_INCOMING = Color.WHITE;
    private static final int WA_EVENT_PILL = 0xffe1f3fb;
    private static final int WA_INK = 0xff111b21;
    private static final int WA_MUTED = 0xff667781;
    private static final int WA_DIVIDER = 0xffe9edef;
    private static final int WA_DANGER = 0xffb42318;
    private static final int WHITE = Color.WHITE;
    private static final int[] AVATAR_COLORS = {
        0xff008069, 0xff128c7e, 0xff215bb4, 0xff6b5dde, 0xffc2410c, 0xff0f766e, 0xff7c3aed
    };
    private static final String[] REACTIONS = {"👍", "❤️", "😂", "😮", "😢", "🎉"};

    private final ExecutorService requests = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private HuskyApi api;
    private PolicyDocuments policies;

    private LinearLayout root;
    private TextView status;
    private TextView roomSubtitle;
    private TextView mutedBanner;
    private LinearLayout replyBanner;
    private TextView replyBannerText;
    private ScrollView thread;
    private LinearLayout messages;
    private EditText composer;
    private Button sendButton;

    private String username = "";
    private boolean signedInAccount;
    private String roomId;
    private String roomAdminKey = "";
    private String myRole = "member";
    private boolean amCreator;
    private String myDisplayName = "";
    private long replyToId = 0;
    private String replyToPreview = "";
    private String rendered = "";
    private JSONObject currentThread;
    private JSONArray cachedRooms = new JSONArray();
    private String roomFilter = "";
    private String pendingSharedText = "";
    private boolean busy;
    private boolean refreshing;
    private boolean visible;
    private boolean destroyed;
    private boolean showingAccountForm;
    private boolean checkedUpdates;
    private int viewVersion;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (!visible || roomId == null) return;
            refreshChat();
            main.postDelayed(this, 4000);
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
        getPreferences(MODE_PRIVATE).edit().remove("adult_18_confirmed").apply();
        handleIncomingIntent(getIntent());
        openHusky();
        checkForUpdates(true);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (shared == null) {
            CharSequence cs = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            shared = cs == null ? "" : cs.toString();
        }
        shared = shared.trim();
        if (shared.isEmpty()) return;
        if (shared.length() > 255) shared = shared.substring(0, 255);
        pendingSharedText = shared;
        if (roomId != null && composer != null) {
            composer.setText(pendingSharedText);
            composer.setSelection(pendingSharedText.length());
            pendingSharedText = "";
            toast("Shared text ready to send.");
        } else if (root != null) {
            toast("Choose a room to send the shared text.");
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
        if (roomId != null) leaveRoom(true);
        else if (showingAccountForm) showAccountOptions();
        else if (!moveTaskToBack(false)) finish();
    }

    private void openHusky() {
        if (busy) return;
        try {
            api = new HuskyApi(this, BuildConfig.BACKEND_URL);
        } catch (IllegalArgumentException error) {
            simpleScreen("Husky", "Connection unavailable");
            showConnectionProblem("This build is missing a valid Husky server address.");
            return;
        }
        if (!api.hasSavedSession()) {
            showAccountOptions();
            return;
        }
        simpleScreen("Husky", "Connecting…");
        run(() -> api.request("GET", "account", null), data -> {
            JSONObject account = data.optJSONObject("account");
            if (account == null) {
                signedInAccount = false;
                if (hasGuestAccepted()) showRooms();
                else showAccountOptions();
            } else {
                signedIn(account);
            }
        }, error -> showConnectionProblem(errorMessage(error)));
    }

    private void showConnectionProblem(String message) {
        status.setText(message);
        root.addView(waButton("Retry", true, this::openHusky));
        root.addView(space(8));
        root.addView(waButton("Privacy & safety", false, this::showPolicyMenu));
    }

    private boolean hasGuestAccepted() {
        return policies.version().equals(getPreferences(MODE_PRIVATE).getString("terms:guest", ""));
    }

    private void showAccountOptions() {
        username = "";
        signedInAccount = false;
        simpleScreen("Husky", "Temporary, private group chats");

        LinearLayout card = column();
        card.setBackground(shape(WHITE, 16));
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.addView(label("Welcome to Husky", 20, WA_INK, true));
        card.addView(label("Sign in to keep your username across devices, or continue as a guest.", 14, WA_MUTED));
        card.addView(space(14));
        card.addView(waButton("Sign in", true, () -> showAuth(false)));
        card.addView(space(8));
        card.addView(waButton("Create account", false, () -> showAuth(true)));
        card.addView(space(8));
        card.addView(waButton("Continue as Guest", false, this::continueAsGuest));
        root.addView(card);

        root.addView(space(14));
        root.addView(waButton("Privacy & safety", false, this::showPolicyMenu));
    }

    private void continueAsGuest() {
        username = "";
        signedInAccount = false;
        if (hasGuestAccepted()) showRooms();
        else showPolicyAcceptance(true);
    }

    private void showAuth(boolean signup) {
        simpleScreen(signup ? "Create account" : "Sign in",
            signup ? "Keep the same username everywhere" : "Use your Husky username or email");
        showingAccountForm = true;

        LinearLayout card = column();
        card.setBackground(shape(WHITE, 16));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        EditText name = field(signup ? "Username (3–24 chars)" : "Username or email", InputType.TYPE_CLASS_TEXT, signup ? 24 : 254);
        card.addView(name);
        EditText email = field("Email address", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 254);
        if (signup) card.addView(email);
        EditText password = field("Password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 128);
        card.addView(password);

        CheckBox acceptance = acceptanceBox();
        if (signup) {
            card.addView(space(8));
            card.addView(waButton("Read terms & community rules", false, () -> showPolicy(PolicyDocuments.Page.TERMS)));
            card.addView(acceptance);
        }

        card.addView(space(12));
        card.addView(waButton(signup ? "Create account" : "Sign in", true, () -> {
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
        card.addView(space(8));
        card.addView(waButton("Back", false, () -> { if (!busy) showAccountOptions(); }));
        root.addView(card);
    }

    private void signedIn(JSONObject account) {
        username = account.optString("username");
        signedInAccount = !username.isEmpty();
        if (policies.version().equals(getPreferences(MODE_PRIVATE).getString("terms:" + accountKey(), ""))) {
            showRooms();
        } else showPolicyAcceptance(false);
    }

    private String accountKey() {
        return accountKey(username);
    }

    private String accountKey(String handle) {
        return api.host() + "|" + (handle == null || handle.isEmpty() ? "guest" : handle.toLowerCase(Locale.ROOT));
    }

    private void savePolicyAcceptance(String handle) {
        String key = (handle == null || handle.isEmpty()) ? "terms:guest" : "terms:" + accountKey(handle);
        getPreferences(MODE_PRIVATE).edit().putString(key, policies.version()).apply();
    }

    private CheckBox acceptanceBox() {
        CheckBox box = new CheckBox(this);
        box.setText("I accept the terms and community rules.");
        box.setTextColor(WA_INK);
        box.setMinHeight(dp(48));
        return box;
    }

    private void showPolicyAcceptance(boolean guestMode) {
        simpleScreen("Review Husky’s rules", "Read and accept before joining chats");
        LinearLayout card = column();
        card.setBackground(shape(WHITE, 16));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.addView(waButton("Terms & community rules", false, () -> showPolicy(PolicyDocuments.Page.TERMS)));
        card.addView(space(8));
        card.addView(waButton("Privacy policy", false, () -> showPolicy(PolicyDocuments.Page.PRIVACY)));
        CheckBox acceptance = acceptanceBox();
        card.addView(acceptance);
        card.addView(space(10));
        card.addView(waButton("Agree & continue", true, () -> {
            if (!acceptance.isChecked()) {
                status.setText("Accept the terms and community rules to continue.");
                return;
            }
            savePolicyAcceptance(guestMode ? "" : username);
            showRooms();
        }));
        card.addView(space(8));
        card.addView(waButton("Back", false, () -> {
            if (guestMode) showAccountOptions();
            else signOut();
        }));
        root.addView(card);
    }

    // =========================================================================
    // WHATSAPP-STYLE CHATS LIST (ACTIVE ROOMS)
    // =========================================================================
    private void showRooms() {
        roomId = null;
        roomAdminKey = "";
        myRole = "member";
        amCreator = false;
        replyToId = 0;
        replyToPreview = "";
        currentThread = null;
        main.removeCallbacks(refresh);
        viewVersion++;
        showingAccountForm = false;
        hideKeyboard();

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(WHITE);
        frame.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, 0, bars.right, bars.bottom);
            return insets;
        });

        LinearLayout page = column();
        frame.addView(page, new FrameLayout.LayoutParams(-1, -1));

        // WhatsApp Green Header
        LinearLayout topBar = column();
        topBar.setBackgroundColor(WA_TEAL);
        topBar.setOnApplyWindowInsetsListener((v, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout());
            v.setPadding(dp(16), dp(10) + bars.top, dp(8), dp(10));
            return insets;
        });

        LinearLayout headerRow = row();
        LinearLayout titleCol = column();
        TextView brand = label("Husky", 21, WHITE, true);
        TextView sub = label(signedInAccount ? "@" + username : "Guest mode", 13, 0xffd9fdd3);
        titleCol.addView(brand);
        titleCol.addView(sub);
        headerRow.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        EditText searchInput = field("Search rooms or code…", InputType.TYPE_CLASS_TEXT, 48);
        searchInput.setVisibility(View.GONE);
        searchInput.setText(roomFilter);

        headerRow.addView(iconAction("🔍", "Search rooms", () -> {
            if (searchInput.getVisibility() == View.VISIBLE) {
                searchInput.setVisibility(View.GONE);
                searchInput.setText("");
                roomFilter = "";
                renderRoomsList();
            } else {
                searchInput.setVisibility(View.VISIBLE);
                searchInput.requestFocus();
            }
        }));
        headerRow.addView(iconAction("🔑", "Join by room code", () -> {
            if (!busy) showJoinDialog("", false);
        }));
        headerRow.addView(overflowAction(anchor -> {
            PopupMenu menu = new PopupMenu(this, anchor);
            menu.getMenu().add(0, 1, 0, "Create new room");
            menu.getMenu().add(0, 2, 1, "Join by room code");
            menu.getMenu().add(0, 3, 2, "Refresh rooms");
            menu.getMenu().add(0, 4, 3, signedInAccount ? "Account & settings" : "Sign in / Sign up");
            menu.getMenu().add(0, 5, 4, "Check for updates");
            menu.getMenu().add(0, 6, 5, "Privacy & safety");
            if (signedInAccount) menu.getMenu().add(0, 7, 6, "Sign out");
            menu.setOnMenuItemClickListener(item -> {
                switch (item.getItemId()) {
                    case 1 -> showCreateRoomDialog();
                    case 2 -> showJoinDialog("", false);
                    case 3 -> fetchRooms();
                    case 4 -> { if (signedInAccount) showSettings(); else showAccountOptions(); }
                    case 5 -> checkForUpdates(false);
                    case 6 -> showPolicyMenu();
                    case 7 -> signOut();
                }
                return true;
            });
            menu.show();
        }));
        topBar.addView(headerRow);
        topBar.addView(searchInput);
        page.addView(topBar);

        status = label("", 13, WA_DANGER);
        status.setPadding(dp(16), dp(4), dp(16), dp(2));
        status.setVisibility(View.GONE);
        page.addView(status);

        if (!pendingSharedText.isEmpty()) {
            LinearLayout shareHint = row();
            shareHint.setBackgroundColor(WA_TEAL_LIGHT);
            shareHint.setPadding(dp(14), dp(8), dp(10), dp(8));
            TextView hintText = label("Shared text ready — tap a room to send it", 13, WA_TEAL, true);
            shareHint.addView(hintText, new LinearLayout.LayoutParams(0, -2, 1));
            TextView clearShare = label("✕", 15, WA_MUTED, true);
            clearShare.setPadding(dp(8), dp(2), dp(8), dp(2));
            clearShare.setOnClickListener(v -> { pendingSharedText = ""; shareHint.setVisibility(View.GONE); });
            shareHint.addView(clearShare);
            page.addView(shareHint);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root = column();
        scroll.addView(root);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                roomFilter = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                renderRoomsList();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        // WhatsApp Floating Action Button (+ New Room)
        TextView fab = new TextView(this);
        fab.setText("＋");
        fab.setTextSize(26);
        fab.setTextColor(WHITE);
        fab.setGravity(Gravity.CENTER);
        fab.setContentDescription("Create room");
        fab.setBackground(shape(WA_TEAL, 28));
        fab.setElevation(dp(6));
        fab.setOnClickListener(v -> { if (!busy) showCreateRoomDialog(); });
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM | Gravity.END);
        fabLp.setMargins(0, 0, dp(20), dp(22));
        frame.addView(fab, fabLp);

        setContentView(frame);
        fetchRooms();
    }

    private void fetchRooms() {
        run(() -> api.request("GET", "rooms", null), data -> {
            cachedRooms = data.optJSONArray("rooms");
            if (cachedRooms == null) cachedRooms = new JSONArray();
            status.setVisibility(View.GONE);
            renderRoomsList();
        }, error -> {
            status.setVisibility(View.VISIBLE);
            showError(error);
            root.removeAllViews();
            LinearLayout wrap = column();
            wrap.setPadding(dp(20), dp(20), dp(20), dp(20));
            wrap.addView(waButton("Retry", true, this::fetchRooms));
            root.addView(wrap);
        });
    }

    private void renderRoomsList() {
        if (root == null || roomId != null) return;
        root.removeAllViews();
        int shown = 0;
        for (int i = 0; i < cachedRooms.length(); i++) {
            JSONObject room = cachedRooms.optJSONObject(i);
            if (room == null) continue;
            String code = room.optString("id");
            String name = room.optString("name", code);
            String creator = room.optString("creatorName", "Guest");
            if (!roomFilter.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(roomFilter)
                && !code.toLowerCase(Locale.ROOT).contains(roomFilter)
                && !creator.toLowerCase(Locale.ROOT).contains(roomFilter)) continue;

            boolean locked = room.optBoolean("hasPassword");
            boolean isYourRoom = room.optBoolean("isYourRoom");
            int membersCount = room.optInt("memberCount");
            int onlineCount = room.optInt("onlineCount");
            long expiresAt = room.optLong("expiresAt");

            LinearLayout item = row();
            item.setPadding(dp(14), dp(12), dp(14), dp(12));
            item.setBackgroundColor(WHITE);

            // Circular WhatsApp Avatar
            TextView avatar = new TextView(this);
            String initials = name.isEmpty() ? "H" : name.substring(0, 1).toUpperCase(Locale.ROOT);
            avatar.setText(initials);
            avatar.setTextSize(19);
            avatar.setTypeface(Typeface.DEFAULT_BOLD);
            avatar.setTextColor(WHITE);
            avatar.setGravity(Gravity.CENTER);
            int avatarColor = AVATAR_COLORS[Math.abs(code.hashCode()) % AVATAR_COLORS.length];
            avatar.setBackground(shape(avatarColor, 24));
            LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(48), dp(48));
            avLp.rightMargin = dp(12);
            item.addView(avatar, avLp);

            // Middle column: Room Name + Creator/Members
            LinearLayout mid = column();
            String titleLine = name + (locked ? "  🔒" : "");
            TextView nameView = label(titleLine, 16, WA_INK, true);
            nameView.setSingleLine();
            nameView.setEllipsize(TextUtils.TruncateAt.END);
            mid.addView(nameView);

            String meta = (isYourRoom ? "Your room · " : "By " + creator + " · ")
                + onlineCount + "/" + membersCount + " online";
            TextView metaView = label(meta, 13, WA_MUTED);
            metaView.setSingleLine();
            metaView.setEllipsize(TextUtils.TruncateAt.END);
            mid.addView(metaView);
            item.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));

            // Right column: Expiry + Room Code pill
            LinearLayout right = column();
            right.setGravity(Gravity.END);
            right.addView(label(formatExpiryShort(expiresAt), 11, WA_MUTED));
            TextView codePill = label(code, 11, WA_TEAL, true);
            codePill.setBackground(shape(WA_TEAL_LIGHT, 8));
            codePill.setPadding(dp(7), dp(2), dp(7), dp(2));
            right.addView(codePill);
            item.addView(right);

            item.setOnClickListener(v -> {
                if (busy) return;
                if (locked && !isYourRoom) showJoinDialog(code, true);
                else joinRoom(code, "", signedInAccount ? username : "");
            });
            root.addView(item);

            View divider = new View(this);
            divider.setBackgroundColor(WA_DIVIDER);
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(-1, dp(1));
            divLp.leftMargin = dp(74);
            root.addView(divider, divLp);
            shown++;
        }

        if (shown == 0) {
            LinearLayout empty = column();
            empty.setPadding(dp(24), dp(48), dp(24), dp(24));
            empty.setGravity(Gravity.CENTER);
            empty.addView(label(roomFilter.isEmpty() ? "No active chat rooms yet" : "No rooms match \"" + roomFilter + "\"", 16, WA_MUTED));
            empty.addView(space(12));
            empty.addView(waButton("Create a room", true, this::showCreateRoomDialog));
            root.addView(empty);
        }
    }

    private void showCreateRoomDialog() {
        LinearLayout form = column();
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText name = field("Room name (optional)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 48);
        EditText creatorField = field("Your name (optional)", InputType.TYPE_CLASS_TEXT, 24);
        if (signedInAccount) {
            creatorField.setText(username);
            creatorField.setEnabled(false);
        }
        EditText password = field("Member password (optional, min 8 chars)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 64);
        EditText expiry = field("Expires in minutes (1–43200)", InputType.TYPE_CLASS_NUMBER, 5);
        expiry.setText("1440");
        EditText desc = field("Description (optional)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 180);

        form.addView(name);
        form.addView(creatorField);
        form.addView(password);
        form.addView(expiry);
        form.addView(desc);

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("New chat room")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Create", null)
            .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int mins;
            try { mins = Integer.parseInt(value(expiry)); } catch (NumberFormatException e) { mins = 0; }
            String pass = password.getText().toString();
            if (mins < 1 || mins > 43200 || (!pass.isEmpty() && pass.length() < 8)) {
                toast("Expiry must be 1–43200 min, and password (if set) at least 8 characters.");
                return;
            }
            JSONObject body = json(
                "name", value(name),
                "creatorName", signedInAccount ? username : value(creatorField),
                "password", pass,
                "expiresMinutes", mins,
                "description", value(desc)
            );
            dialog.dismiss();
            run(() -> api.request("POST", "rooms", body), data -> {
                String generatedKey = data.optString("adminKey", "");
                roomAdminKey = generatedKey;
                enterRoom(data);
                if (!generatedKey.isEmpty()) {
                    new AlertDialog.Builder(this)
                        .setTitle("Admin password")
                        .setMessage("Save this admin key to log in as ADMIN from any device:\n\n" + generatedKey)
                        .setPositiveButton("Copy", (d, w) -> copyText("Admin password", generatedKey))
                        .setNegativeButton("OK", null)
                        .show();
                }
            }, this::showErrorToast);
        });
    }

    private void showJoinDialog(String existingCode, boolean locked) {
        LinearLayout form = column();
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText codeField = field("6-character Room Code", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, 12);
        codeField.setText(existingCode);
        EditText nameField = field("Your display name (blank = auto)", InputType.TYPE_CLASS_TEXT, 24);
        if (signedInAccount) {
            nameField.setText(username);
            nameField.setEnabled(false);
        }
        EditText passField = field(locked ? "Room password or Admin key" : "Room / Admin password (if any)",
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 64);

        form.addView(codeField);
        form.addView(nameField);
        form.addView(passField);

        new AlertDialog.Builder(this)
            .setTitle("Join room")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Join", (d, w) -> joinRoom(value(codeField), passField.getText().toString(),
                signedInAccount ? username : value(nameField)))
            .show();
    }

    private void joinRoom(String rawCode, String password, String displayName) {
        String code = rawCode.toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9]{6}")) {
            toast("Enter a valid 6-character room code.");
            return;
        }
        boolean anonymous = !signedInAccount && displayName.isEmpty() && password.isEmpty();
        JSONObject body = json("password", password, "displayName", displayName, "anonymous", anonymous);
        String headerKey = password.isEmpty() ? null : password;
        run(() -> api.request("POST", "rooms/" + code + "/join", body, headerKey), data -> {
            JSONObject mem = data.optJSONObject("member");
            roomAdminKey = (mem != null && "admin".equals(mem.optString("role")) && headerKey != null) ? headerKey : "";
            enterRoom(data);
        }, this::showErrorToast);
    }

    // =========================================================================
    // WHATSAPP-STYLE CHAT ROOM SCREEN
    // =========================================================================
    private void enterRoom(JSONObject data) {
        JSONObject room = data.optJSONObject("room");
        if (room == null || !room.optString("id").matches("[A-Z0-9]{6}")) {
            toast("The server did not return a valid room.");
            return;
        }
        roomId = room.optString("id");
        JSONObject mem = data.optJSONObject("member");
        if (mem != null) {
            myRole = mem.optString("role", "member");
            amCreator = mem.optBoolean("isCreator");
            myDisplayName = mem.optString("displayName", username);
        }
        rendered = "";
        currentThread = null;
        replyToId = 0;
        replyToPreview = "";
        viewVersion++;
        hideKeyboard();

        LinearLayout page = column();
        page.setBackgroundColor(WA_WALLPAPER);
        page.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            var keyboard = insets.getInsets(WindowInsets.Type.ime());
            view.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, keyboard.bottom));
            return WindowInsets.CONSUMED;
        });

        // WhatsApp Chat Top Bar
        LinearLayout topBar = row();
        topBar.setBackgroundColor(WA_TEAL);
        topBar.setOnApplyWindowInsetsListener((v, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout());
            v.setPadding(dp(4), dp(8) + bars.top, dp(6), dp(8));
            return insets;
        });

        topBar.addView(iconAction("←", "Back to rooms", () -> leaveRoom(true)));

        String roomName = room.optString("name", roomId);
        TextView avatar = new TextView(this);
        avatar.setText(roomName.isEmpty() ? "H" : roomName.substring(0, 1).toUpperCase(Locale.ROOT));
        avatar.setTextSize(16);
        avatar.setTypeface(Typeface.DEFAULT_BOLD);
        avatar.setTextColor(WHITE);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(shape(WA_TEAL_DARK, 19));
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        avLp.rightMargin = dp(10);
        topBar.addView(avatar, avLp);

        LinearLayout titleCol = column();
        TextView titleView = label(roomName, 17, WHITE, true);
        titleView.setSingleLine();
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        roomSubtitle = label("Room " + roomId + " · " + myDisplayName, 12, 0xffd9fdd3);
        roomSubtitle.setSingleLine();
        roomSubtitle.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(titleView);
        titleCol.addView(roomSubtitle);
        titleCol.setOnClickListener(v -> showRoomInfoDialog());
        topBar.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        topBar.addView(iconAction("🔗", "Share invite", this::shareInvite));
        topBar.addView(overflowAction(anchor -> {
            PopupMenu menu = new PopupMenu(this, anchor);
            menu.getMenu().add(0, 1, 0, "Edit my username");
            menu.getMenu().add(0, 2, 1, "People here");
            menu.getMenu().add(0, 3, 2, "Room info & rules");
            if ("admin".equals(myRole)) menu.getMenu().add(0, 4, 3, "Room settings");
            menu.getMenu().add(0, 5, 4, "Leave room");
            menu.setOnMenuItemClickListener(item -> {
                switch (item.getItemId()) {
                    case 1 -> showRenameDialog();
                    case 2 -> showMembersDialog();
                    case 3 -> showRoomInfoDialog();
                    case 4 -> showRoomSettingsDialog();
                    case 5 -> leaveRoom(true);
                }
                return true;
            });
            menu.show();
        }));
        page.addView(topBar);

        status = label("", 13, WA_DANGER);
        status.setPadding(dp(12), dp(2), dp(12), dp(2));
        status.setVisibility(View.GONE);
        page.addView(status);

        // Messages Thread
        thread = new ScrollView(this);
        thread.setFillViewport(true);
        messages = column();
        messages.setPadding(dp(10), dp(10), dp(10), dp(10));
        messages.setGravity(Gravity.BOTTOM);
        thread.addView(messages);
        page.addView(thread, new LinearLayout.LayoutParams(-1, 0, 1));

        // Muted Banner
        mutedBanner = label("You are muted by an admin. You can still read messages.", 13, WA_DANGER);
        mutedBanner.setBackgroundColor(0xfffff2f2);
        mutedBanner.setPadding(dp(14), dp(8), dp(14), dp(8));
        mutedBanner.setVisibility(View.GONE);
        page.addView(mutedBanner);

        // Reply Preview Banner
        replyBanner = row();
        replyBanner.setBackgroundColor(WHITE);
        replyBanner.setPadding(dp(12), dp(6), dp(8), dp(6));
        replyBanner.setVisibility(View.GONE);
        View replyAccent = new View(this);
        replyAccent.setBackgroundColor(WA_TEAL);
        LinearLayout.LayoutParams accLp = new LinearLayout.LayoutParams(dp(4), dp(28));
        accLp.rightMargin = dp(8);
        replyBanner.addView(replyAccent, accLp);
        replyBannerText = label("", 13, WA_INK);
        replyBannerText.setSingleLine();
        replyBannerText.setEllipsize(TextUtils.TruncateAt.END);
        replyBanner.addView(replyBannerText, new LinearLayout.LayoutParams(0, -2, 1));
        TextView cancelReply = label("✕", 16, WA_MUTED, true);
        cancelReply.setPadding(dp(10), dp(4), dp(10), dp(4));
        cancelReply.setOnClickListener(v -> clearReply());
        replyBanner.addView(cancelReply);
        page.addView(replyBanner);

        // WhatsApp Bottom Composer Bar
        LinearLayout composerBar = row();
        composerBar.setPadding(dp(8), dp(6), dp(8), dp(8));
        composerBar.setBackgroundColor(WA_WALLPAPER);

        LinearLayout pill = row();
        pill.setBackground(shape(WHITE, 24));
        pill.setPadding(dp(8), dp(2), dp(8), dp(2));

        TextView emojiBtn = new TextView(this);
        emojiBtn.setText("☺");
        emojiBtn.setTextSize(20);
        emojiBtn.setTextColor(WA_MUTED);
        emojiBtn.setPadding(dp(6), dp(6), dp(6), dp(6));
        emojiBtn.setOnClickListener(v -> showQuickEmojiPicker());
        pill.addView(emojiBtn);

        composer = new EditText(this);
        composer.setHint("Message");
        composer.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        composer.setMaxLines(4);
        composer.setFilters(new InputFilter[] {new InputFilter.LengthFilter(255)});
        composer.setTextColor(WA_INK);
        composer.setHintTextColor(WA_MUTED);
        composer.setTextSize(16);
        composer.setBackground(null);
        composer.setPadding(dp(6), dp(10), dp(6), dp(10));
        pill.addView(composer, new LinearLayout.LayoutParams(0, -2, 1));
        composerBar.addView(pill, new LinearLayout.LayoutParams(0, -2, 1));

        sendButton = new Button(this);
        sendButton.setText("➤");
        sendButton.setTextSize(18);
        sendButton.setTextColor(WHITE);
        sendButton.setBackground(shape(WA_TEAL, 24));
        sendButton.setOnClickListener(v -> send());
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(dp(46), dp(46));
        sendLp.leftMargin = dp(6);
        composerBar.addView(sendButton, sendLp);

        page.addView(composerBar);
        setContentView(page);
        if (!pendingSharedText.isEmpty()) {
            composer.setText(pendingSharedText);
            composer.setSelection(pendingSharedText.length());
            pendingSharedText = "";
        }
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
        String key = roomAdminKey;
        int version = viewVersion;
        requests.execute(() -> {
            try {
                JSONObject data = api.request("GET", "rooms/" + code, null, key);
                main.post(() -> {
                    refreshing = false;
                    if (!destroyed && viewVersion == version) displayThread(data);
                });
            } catch (Exception error) {
                main.post(() -> {
                    refreshing = false;
                    if (destroyed || viewVersion != version) return;
                    if (error instanceof HuskyApi.ApiException apiError && (apiError.status == 404 || apiError.status == 403)) {
                        toast(error.getMessage());
                        showRooms();
                    }
                });
            }
        });
    }

    private void displayThread(JSONObject data) {
        JSONObject room = data.optJSONObject("room");
        JSONObject mem = data.optJSONObject("member");
        if (room == null || mem == null) {
            showRooms();
            return;
        }
        currentThread = data;
        myRole = mem.optString("role", "member");
        amCreator = mem.optBoolean("isCreator");
        myDisplayName = mem.optString("displayName", myDisplayName);

        JSONArray membersArr = data.optJSONArray("members");
        int totalMembers = membersArr == null ? 0 : membersArr.length();
        boolean amMuted = false;
        long nowMs = System.currentTimeMillis();
        int onlineCount = 0;
        if (membersArr != null) {
            for (int i = 0; i < membersArr.length(); i++) {
                JSONObject m = membersArr.optJSONObject(i);
                if (m == null) continue;
                if (nowMs - m.optLong("lastSeen") < 30000) onlineCount++;
                if (myDisplayName.equals(m.optString("displayName")) && m.optBoolean("muted")) amMuted = true;
            }
        }
        mutedBanner.setVisibility(amMuted ? View.VISIBLE : View.GONE);
        composer.setEnabled(!amMuted);
        sendButton.setEnabled(!amMuted);

        long expiresAt = room.optLong("expiresAt");
        String exp = expiresAt > 0 ? formatExpiryShort(expiresAt) : "";
        roomSubtitle.setText(onlineCount + "/" + totalMembers + " online · " + myDisplayName
            + ("admin".equals(myRole) ? " (ADMIN)" : "") + (exp.isEmpty() ? "" : " · " + exp));

        JSONArray entries = data.optJSONArray("messages");
        String snapshot = entries == null ? "[]" : entries.toString();
        if (snapshot.equals(rendered)) return;
        rendered = snapshot;

        Map<Long, JSONObject> byId = new HashMap<>();
        if (entries != null) {
            for (int i = 0; i < entries.length(); i++) {
                JSONObject m = entries.optJSONObject(i);
                if (m != null) byId.put(m.optLong("id"), m);
            }
        }

        boolean nearBottom = messages.getHeight() - thread.getHeight() - thread.getScrollY() < dp(80);
        int scrollPosition = thread.getScrollY();
        messages.removeAllViews();
        Set<String> blocked = blockedSenders();

        if (entries == null || entries.length() == 0) {
            TextView empty = label("No messages yet. Say hello!", 13, WA_MUTED);
            empty.setBackground(shape(WA_EVENT_PILL, 12));
            empty.setPadding(dp(12), dp(6), dp(12), dp(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            messages.addView(empty, lp);
        } else {
            for (int i = 0; i < entries.length(); i++) {
                JSONObject message = entries.optJSONObject(i);
                if (message == null) continue;
                String kind = message.optString("kind", "text");
                if ("event".equals(kind)) {
                    TextView event = label(message.optString("text"), 12, WA_MUTED);
                    event.setBackground(shape(WA_EVENT_PILL, 10));
                    event.setPadding(dp(10), dp(4), dp(10), dp(4));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                    lp.gravity = Gravity.CENTER_HORIZONTAL;
                    lp.setMargins(0, dp(4), 0, dp(4));
                    messages.addView(event, lp);
                    continue;
                }
                boolean mine = message.optBoolean("isMine");
                if (!mine && blocked.contains(message.optString("senderId"))) continue;

                LinearLayout bubble = column();
                bubble.setBackground(shape(mine ? WA_OUTGOING : WA_INCOMING, 14));
                bubble.setElevation(dp(1));
                bubble.setPadding(dp(11), dp(7), dp(11), dp(6));
                bubble.setLayoutParams(bubbleLayout(mine));

                if (!mine) {
                    String senderLabel = message.optString("displayName", "Member")
                        + ("admin".equals(message.optString("role")) ? " · ADMIN" : "");
                    int nameColor = AVATAR_COLORS[Math.abs(message.optString("displayName").hashCode()) % AVATAR_COLORS.length];
                    bubble.addView(label(senderLabel, 12, nameColor, true));
                }

                long rId = message.optLong("replyToId");
                if (rId > 0 && byId.containsKey(rId)) {
                    JSONObject parent = byId.get(rId);
                    LinearLayout quote = column();
                    quote.setBackground(shape(0x14000000, 8));
                    quote.setPadding(dp(8), dp(4), dp(8), dp(4));
                    quote.addView(label(parent.optString("displayName", "Member"), 11, WA_TEAL, true));
                    quote.addView(label(parent.optString("text", "Media"), 12, WA_MUTED));
                    bubble.addView(quote);
                    bubble.addView(space(3));
                }

                String bodyText = "text".equals(kind) ? message.optString("text")
                    : ("gif".equals(kind) ? "[GIF] " + message.optString("text", "") : "[Media]");
                bubble.addView(label(bodyText, 15, WA_INK));

                // Reactions row
                JSONArray reactions = message.optJSONArray("reactions");
                if (reactions != null && reactions.length() > 0) {
                    LinearLayout reactRow = row();
                    for (int r = 0; r < reactions.length(); r++) {
                        JSONObject rx = reactions.optJSONObject(r);
                        if (rx == null || rx.optInt("count") <= 0) continue;
                        String emoji = rx.optString("emoji");
                        TextView chip = label(emoji + " " + rx.optInt("count"), 11, WA_INK);
                        chip.setBackground(shape(0x12000000, 10));
                        chip.setPadding(dp(6), dp(2), dp(6), dp(2));
                        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
                        clp.rightMargin = dp(4);
                        chip.setOnClickListener(v -> toggleReaction(message.optLong("id"), emoji));
                        reactRow.addView(chip, clp);
                    }
                    bubble.addView(space(3));
                    bubble.addView(reactRow);
                }

                if (message.optLong("createdAt") > 0) {
                    String stamp = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(message.optLong("createdAt")))
                        + (message.optLong("editedAt") > 0 ? " · edited" : "");
                    TextView time = label(stamp, 10, WA_MUTED);
                    time.setGravity(Gravity.END);
                    bubble.addView(time);
                }

                bubble.setOnClickListener(v -> showMessageActions(message));
                bubble.setOnLongClickListener(v -> { showMessageActions(message); return true; });
                messages.addView(bubble);
            }
        }
        thread.post(() -> {
            if (nearBottom) thread.fullScroll(View.FOCUS_DOWN);
            else thread.scrollTo(0, scrollPosition);
        });
    }

    private void showMessageActions(JSONObject message) {
        long msgId = message.optLong("id");
        boolean mine = message.optBoolean("isMine");
        String sender = message.optString("senderId");
        boolean isAdmin = "admin".equals(myRole);

        LinearLayout sheet = column();
        sheet.setPadding(dp(16), dp(10), dp(16), dp(8));

        // Quick reaction bar
        LinearLayout reactBar = row();
        reactBar.setGravity(Gravity.CENTER_HORIZONTAL);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Message options").setView(sheet)
            .setNegativeButton("Close", null).create();

        for (String emoji : REACTIONS) {
            TextView btn = new TextView(this);
            btn.setText(emoji);
            btn.setTextSize(22);
            btn.setPadding(dp(8), dp(6), dp(8), dp(6));
            btn.setOnClickListener(v -> {
                dialog.dismiss();
                toggleReaction(msgId, emoji);
            });
            reactBar.addView(btn);
        }
        sheet.addView(reactBar);
        sheet.addView(space(8));
        sheet.addView(waButton("Reply", true, () -> {
            dialog.dismiss();
            replyToId = msgId;
            replyToPreview = message.optString("displayName", "Member") + ": " + message.optString("text", "");
            replyBannerText.setText("Replying to " + replyToPreview);
            replyBanner.setVisibility(View.VISIBLE);
            composer.requestFocus();
        }));
        if (mine && "text".equals(message.optString("kind", "text"))) {
            sheet.addView(space(6));
            sheet.addView(waButton("Edit message", false, () -> {
                dialog.dismiss();
                showEditMessageDialog(msgId, message.optString("text", ""));
            }));
        }
        if (mine || isAdmin) {
            sheet.addView(space(6));
            sheet.addView(waButton("Delete message", false, () -> {
                dialog.dismiss();
                run(() -> api.request("DELETE", "rooms/" + roomId + "/messages/" + msgId, null, roomAdminKey),
                    d -> { rendered = ""; refreshChat(); }, this::showErrorToast);
            }));
        }
        if (!mine) {
            sheet.addView(space(6));
            sheet.addView(waButton("Report message", false, () -> {
                dialog.dismiss();
                String details = "Room code: " + roomId + "\nMessage ID: " + msgId
                    + "\nSender: " + message.optString("displayName").replaceAll("[\\r\\n]", " ")
                    + "\n\nDescribe what happened:\n";
                openSupportEmail("Husky message report", details);
            }));
            if (!sender.isEmpty()) {
                sheet.addView(space(6));
                sheet.addView(waButton("Block sender on this phone", false, () -> {
                    dialog.dismiss();
                    Set<String> updated = new HashSet<>(blockedSenders());
                    updated.add(sender);
                    getPreferences(MODE_PRIVATE).edit().putStringSet("blocked:" + accountKey(), updated).apply();
                    if (currentThread != null) { rendered = ""; displayThread(currentThread); }
                    toast("Sender hidden on this phone.");
                }));
            }
        }
        dialog.show();
    }

    private void showEditMessageDialog(long msgId, String currentText) {
        EditText input = field("Edit message", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 255);
        input.setText(currentText);
        LinearLayout box = column();
        box.setPadding(dp(16), dp(8), dp(16), dp(4));
        box.addView(input);
        new AlertDialog.Builder(this)
            .setTitle("Edit message")
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                String text = value(input);
                if (text.isEmpty()) { toast("Message cannot be empty."); return; }
                run(() -> api.request("PATCH", "rooms/" + roomId + "/messages/" + msgId, json("text", text), roomAdminKey),
                    res -> { rendered = ""; refreshChat(); }, this::showErrorToast);
            })
            .show();
    }

    private void toggleReaction(long msgId, String emoji) {
        run(() -> api.request("POST", "rooms/" + roomId + "/messages/" + msgId + "/reactions", json("emoji", emoji), roomAdminKey),
            d -> { rendered = ""; refreshChat(); }, this::showErrorToast);
    }

    private void clearReply() {
        replyToId = 0;
        replyToPreview = "";
        if (replyBanner != null) replyBanner.setVisibility(View.GONE);
    }

    private void showQuickEmojiPicker() {
        String[] quick = {"😀", "😂", "❤️", "👍", "🙏", "🎉", "🔥", "😮", "😢", "😎", "🥳", "🤝"};
        new AlertDialog.Builder(this)
            .setTitle("Insert emoji")
            .setItems(quick, (d, idx) -> {
                if (composer != null) composer.append(quick[idx]);
            })
            .show();
    }

    private void showRenameDialog() {
        EditText input = field("New username (2–24 chars)", InputType.TYPE_CLASS_TEXT, 24);
        input.setText(myDisplayName);
        LinearLayout box = column();
        box.setPadding(dp(16), dp(8), dp(16), dp(4));
        box.addView(input);
        new AlertDialog.Builder(this)
            .setTitle("Edit username")
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                String next = value(input);
                if (next.length() < 2) { toast("Username must be at least 2 characters."); return; }
                run(() -> api.request("PATCH", "rooms/" + roomId + "/username", json("displayName", next), roomAdminKey),
                    res -> {
                        myDisplayName = res.optString("displayName", next);
                        toast("Username updated to " + myDisplayName);
                        rendered = "";
                        refreshChat();
                    }, this::showErrorToast);
            })
            .show();
    }

    private void showMembersDialog() {
        if (currentThread == null) { toast("Loading members…"); return; }
        JSONArray membersArr = currentThread.optJSONArray("members");
        if (membersArr == null || membersArr.length() == 0) { toast("No members loaded."); return; }
        boolean isAdmin = "admin".equals(myRole);
        long nowMs = System.currentTimeMillis();

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = column();
        list.setPadding(dp(14), dp(8), dp(14), dp(8));
        scroll.addView(list);

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("People here (" + membersArr.length() + ")")
            .setView(scroll)
            .setNegativeButton("Close", null)
            .create();

        for (int i = 0; i < membersArr.length(); i++) {
            JSONObject m = membersArr.optJSONObject(i);
            if (m == null) continue;
            String mName = m.optString("displayName", "Member");
            String vId = m.optString("visitorId");
            String role = m.optString("role", "member");
            boolean muted = m.optBoolean("muted");
            boolean mCreator = m.optBoolean("isCreator");
            boolean online = nowMs - m.optLong("lastSeen") < 30000;

            LinearLayout rowView = row();
            rowView.setPadding(dp(4), dp(8), dp(4), dp(8));
            String line = mName + ("admin".equals(role) ? " · ADMIN" : "") + (muted ? " · MUTED" : "");
            LinearLayout info = column();
            info.addView(label(line, 15, WA_INK, true));
            info.addView(label(online ? "● online" : "away", 12, online ? WA_TEAL : WA_MUTED));
            rowView.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

            if (isAdmin && !mName.equals(myDisplayName)) {
                TextView mod = label("Manage", 13, WA_TEAL, true);
                mod.setBackground(shape(WA_TEAL_LIGHT, 8));
                mod.setPadding(dp(10), dp(6), dp(10), dp(6));
                mod.setOnClickListener(v -> {
                    dialog.dismiss();
                    showMemberModerationDialog(vId, mName, muted, "admin".equals(role), mCreator);
                });
                rowView.addView(mod);
            }
            list.addView(rowView);
        }
        dialog.show();
    }

    private void showMemberModerationDialog(String targetId, String name, boolean muted, boolean isTargetAdmin, boolean isTargetCreator) {
        LinearLayout actions = column();
        actions.setPadding(dp(16), dp(8), dp(16), dp(4));
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Moderate " + name)
            .setView(actions)
            .setNegativeButton("Cancel", null)
            .create();

        actions.addView(waButton(muted ? "Unmute" : "Mute", false, () -> {
            dialog.dismiss();
            run(() -> api.request("POST", "rooms/" + roomId + "/" + (muted ? "unmute" : "mute"), json("targetId", targetId), roomAdminKey),
                d -> { toast(name + (muted ? " unmuted" : " muted")); refreshChat(); }, this::showErrorToast);
        }));
        if (!isTargetCreator) {
            actions.addView(space(6));
            actions.addView(waButton(isTargetAdmin ? "Demote from admin" : "Promote to admin", false, () -> {
                dialog.dismiss();
                if (isTargetAdmin) {
                    run(() -> api.request("DELETE", "rooms/" + roomId + "/admins/" + Uri.encode(targetId), null, roomAdminKey),
                        d -> { toast(name + " demoted."); refreshChat(); }, this::showErrorToast);
                } else {
                    run(() -> api.request("POST", "rooms/" + roomId + "/admins", json("targetId", targetId), roomAdminKey),
                        res -> new AlertDialog.Builder(this)
                            .setTitle("Admin key for " + name)
                            .setMessage("Share this admin password privately:\n\n" + res.optString("adminKey"))
                            .setPositiveButton("Copy", (d2, w2) -> copyText("Admin password", res.optString("adminKey")))
                            .setNegativeButton("OK", null)
                            .show(), this::showErrorToast);
                }
            }));
            actions.addView(space(6));
            actions.addView(waButton("Block from room", false, () -> {
                dialog.dismiss();
                run(() -> api.request("POST", "rooms/" + roomId + "/block", json("targetId", targetId), roomAdminKey),
                    d -> { toast(name + " blocked."); refreshChat(); }, this::showErrorToast);
            }));
        }
        dialog.show();
    }

    private void showRoomInfoDialog() {
        JSONObject room = currentThread != null ? currentThread.optJSONObject("room") : null;
        String title = room != null ? room.optString("name", roomId) : roomId;
        String desc = room != null ? room.optString("description", "") : "";
        String rules = room != null ? room.optString("rules", "") : "";
        String msg = "Room code: " + roomId
            + (room != null ? "\nCreated by: " + room.optString("creatorName") : "")
            + "\nAccess: " + (room != null && room.optBoolean("hasPassword") ? "Password protected" : "Open room")
            + (desc.isEmpty() ? "" : "\n\nDescription:\n" + desc)
            + (rules.isEmpty() ? "" : "\n\nRules:\n" + rules);
        new AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton("Copy code", (d, w) -> copyText("Room code", roomId))
            .setNegativeButton("Close", null)
            .show();
    }

    private void showRoomSettingsDialog() {
        JSONObject room = currentThread != null ? currentThread.optJSONObject("room") : null;
        LinearLayout form = column();
        form.setPadding(dp(16), dp(8), dp(16), dp(4));
        EditText name = field("Room name", InputType.TYPE_CLASS_TEXT, 48);
        if (room != null) name.setText(room.optString("name", ""));
        EditText desc = field("Description", InputType.TYPE_CLASS_TEXT, 180);
        if (room != null) desc.setText(room.optString("description", ""));
        EditText rules = field("Room rules", InputType.TYPE_CLASS_TEXT, 500);
        if (room != null) rules.setText(room.optString("rules", ""));
        EditText expiry = field("Lifetime in minutes (1–43200)", InputType.TYPE_CLASS_NUMBER, 5);
        long minsLeft = room != null ? Math.max(1, (room.optLong("expiresAt") - System.currentTimeMillis()) / 60000) : 60;
        expiry.setText(String.valueOf(minsLeft));
        EditText newPass = field("New room password (min 8 chars, blank = keep/skip)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 64);

        form.addView(name);
        form.addView(desc);
        form.addView(rules);
        form.addView(expiry);
        form.addView(newPass);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
            .setTitle("Room settings")
            .setView(scroll)
            .setNegativeButton("Close", null)
            .setPositiveButton("Save", (d, w) -> {
                int mins;
                try { mins = Integer.parseInt(value(expiry)); } catch (NumberFormatException e) { mins = 0; }
                if (mins < 1 || mins > 43200) { toast("Expiry must be 1–43200 minutes."); return; }
                JSONObject settingsBody = json("name", value(name), "description", value(desc), "rules", value(rules), "expiresMinutes", mins);
                String pass = newPass.getText().toString();
                if (!pass.isEmpty() && pass.length() < 8) { toast("Password must be at least 8 characters."); return; }
                run(() -> {
                    JSONObject res = api.request("PATCH", "rooms/" + roomId + "/settings", settingsBody, roomAdminKey);
                    if (!pass.isEmpty()) api.request("PUT", "rooms/" + roomId + "/password", json("password", pass), roomAdminKey);
                    return res;
                }, res -> { toast("Settings saved."); refreshChat(); }, this::showErrorToast);
            });
        if (amCreator) {
            builder.setNeutralButton("Delete room", (d, w) -> new AlertDialog.Builder(this)
                .setTitle("Delete room permanently?")
                .setMessage("All messages and members will be removed.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d2, w2) -> run(
                    () -> api.request("DELETE", "rooms/" + roomId, null, roomAdminKey),
                    res -> { toast("Room deleted."); showRooms(); }, this::showErrorToast))
                .show());
        }
        builder.show();
    }

    private void leaveRoom(boolean sendRequest) {
        String leavingId = roomId;
        String key = roomAdminKey;
        roomId = null;
        roomAdminKey = "";
        main.removeCallbacks(refresh);
        if (sendRequest && leavingId != null) {
            requests.execute(() -> {
                try { api.request("POST", "rooms/" + leavingId + "/leave", json(), key); } catch (Exception ignored) {}
            });
        }
        showRooms();
    }

    private Set<String> blockedSenders() {
        return getPreferences(MODE_PRIVATE).getStringSet("blocked:" + accountKey(), Set.of());
    }

    private void shareInvite() {
        if (roomId == null) return;
        if ("admin".equals(myRole)) {
            run(() -> api.request("POST", "rooms/" + roomId + "/invite", json(), roomAdminKey), data -> {
                String token = data.optString("inviteToken", "");
                String url = token.isEmpty()
                    ? api.host() + "/?room=" + roomId
                    : api.host() + "/?room=" + roomId + "&invite=" + Uri.encode(token);
                Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "Join Husky room " + roomId + "\n" + url);
                startActivity(Intent.createChooser(share, "Share room invite"));
            }, this::showErrorToast);
        } else {
            String invitation = "Join Husky room " + roomId + "\n" + api.host() + "/?room=" + roomId;
            Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, invitation);
            startActivity(Intent.createChooser(share, "Share room invite"));
        }
    }

    private void send() {
        if (busy || roomId == null) return;
        String text = value(composer);
        if (text.isEmpty()) return;
        String code = roomId;
        String key = roomAdminKey;
        long rId = replyToId;
        EditText activeComposer = composer;
        sendButton.setEnabled(false);
        JSONObject body = rId > 0
            ? json("text", text, "kind", "text", "replyToId", rId)
            : json("text", text, "kind", "text");
        run(() -> api.request("POST", "rooms/" + code + "/messages", body, key), data -> {
            if (value(activeComposer).equals(text)) activeComposer.setText("");
            clearReply();
            sendButton.setEnabled(true);
            refreshChat();
        }, error -> {
            sendButton.setEnabled(true);
            showErrorToast(error);
        });
    }

    private void showSettings() {
        simpleScreen("Settings", signedInAccount ? "@" + username + " · Permanent username" : "Guest session");
        LinearLayout card = column();
        card.setBackground(shape(WHITE, 16));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.addView(label("Android chat screens block screenshots. Shared invites contain the room code and link.", 14, WA_MUTED));
        card.addView(space(12));
        card.addView(waButton("Check for updates", false, () -> checkForUpdates(false)));
        card.addView(space(8));
        card.addView(waButton("Privacy & safety", false, this::showPolicyMenu));
        card.addView(space(8));
        card.addView(waButton("About Husky", false, () ->
            new AlertDialog.Builder(this).setTitle("Husky")
                .setMessage("Version " + BuildConfig.VERSION_NAME).setPositiveButton("Close", null).show()));
        if (signedInAccount) {
            card.addView(space(8));
            card.addView(waButton("Sign out", false, this::signOut));
        }
        card.addView(space(8));
        card.addView(waButton("Back to chats", true, () -> { if (!busy) showRooms(); }));
        root.addView(card);
    }

    private void signOut() {
        run(() -> {
            JSONObject response = api.request("POST", "account/logout", json());
            api.forgetSession();
            return response;
        }, data -> showAccountOptions(), this::showError);
    }

    private void showPolicyMenu() {
        LinearLayout links = column();
        links.setPadding(dp(18), dp(8), dp(18), dp(12));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(links);
        AlertDialog menu = new AlertDialog.Builder(this).setTitle("Privacy and safety")
            .setView(scroll).setNegativeButton("Close", null).create();
        for (PolicyDocuments.Page page : PolicyDocuments.Page.values()) {
            links.addView(waButton(page.label, false, () -> showPolicy(page)));
            links.addView(space(6));
        }
        if (!blockedSenders().isEmpty()) {
            links.addView(waButton("Clear blocked senders on this phone", false, () ->
                new AlertDialog.Builder(this).setTitle("Unblock all senders?")
                    .setMessage("Their messages can appear in chat again on this phone.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Unblock all", (dialog, which) -> {
                        getPreferences(MODE_PRIVATE).edit().remove("blocked:" + accountKey()).apply();
                        menu.dismiss();
                        toast("Blocked sender list cleared.");
                    }).show()));
        }
        menu.show();
    }

    private void showPolicy(PolicyDocuments.Page page) {
        ScrollView scroll = new ScrollView(this);
        TextView text = label("", 16, WA_INK);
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

    // =========================================================================
    // UI HELPERS
    // =========================================================================
    private void simpleScreen(String title, String detail) {
        viewVersion++;
        showingAccountForm = false;
        hideKeyboard();

        LinearLayout page = column();
        page.setBackgroundColor(WA_WALLPAPER);
        page.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            var keyboard = insets.getInsets(WindowInsets.Type.ime());
            view.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, keyboard.bottom));
            return WindowInsets.CONSUMED;
        });

        LinearLayout header = column();
        header.setBackgroundColor(WA_TEAL);
        header.setOnApplyWindowInsetsListener((v, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout());
            v.setPadding(dp(18), dp(14) + bars.top, dp(18), dp(14));
            return insets;
        });
        header.addView(label(title, 22, WHITE, true));
        if (!detail.isEmpty()) header.addView(label(detail, 13, 0xffd9fdd3));
        page.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root = column();
        root.setPadding(dp(16), dp(14), dp(16), dp(16));
        status = label("", 13, WA_DANGER);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        scroll.addView(root);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(page);
    }

    private void checkForUpdates(boolean silent) {
        if (silent && checkedUpdates) return;
        checkedUpdates = true;
        if (!silent) toast("Checking GitHub releases…");
        requests.execute(() -> {
            HttpsURLConnection conn = null;
            try {
                conn = (HttpsURLConnection) URI.create("https://api.github.com/repos/Chillbroz005/chat_room/releases/latest")
                    .toURL().openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "Husky-Android/" + BuildConfig.VERSION_NAME);
                int status = conn.getResponseCode();
                if (status != 200) {
                    if (!silent) main.post(() -> toast("No published GitHub release found yet."));
                    return;
                }
                var out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                try (InputStream in = conn.getInputStream()) {
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                }
                JSONObject release = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
                String tag = release.optString("tag_name", "");
                int remoteCode = parseReleaseVersionCode(tag);
                String apkUrl = "";
                JSONArray assets = release.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a == null) continue;
                        String name = a.optString("name", "").toLowerCase(Locale.ROOT);
                        if (name.endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "");
                            if (name.contains("release")) break;
                        }
                    }
                }
                final String finalUrl = apkUrl.isEmpty() ? release.optString("html_url", "") : apkUrl;
                final int finalCode = remoteCode;
                main.post(() -> {
                    if (destroyed) return;
                    if (finalCode > BuildConfig.VERSION_CODE && !finalUrl.isEmpty()) {
                        new AlertDialog.Builder(this)
                            .setTitle("Update available (" + tag + ")")
                            .setMessage("A newer version of Husky is available on GitHub (current v" + BuildConfig.VERSION_NAME + ").")
                            .setNegativeButton("Later", null)
                            .setPositiveButton("Download APK", (d, w) -> {
                                try {
                                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(finalUrl)));
                                } catch (ActivityNotFoundException e) {
                                    toast("Open in browser: " + finalUrl);
                                }
                            })
                            .show();
                    } else if (!silent) {
                        toast("Husky is up to date (v" + BuildConfig.VERSION_NAME + ").");
                    }
                });
            } catch (Exception ignored) {
                if (!silent) main.post(() -> toast("Could not check for updates right now."));
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static int parseReleaseVersionCode(String tag) {
        if (tag == null) return 0;
        Matcher m = Pattern.compile("^android-v(\\d+)\\.(\\d+)\\.(\\d+)$").matcher(tag.trim());
        if (!m.matches()) return 0;
        try {
            int major = Integer.parseInt(m.group(1));
            int minor = Integer.parseInt(m.group(2));
            int patch = Integer.parseInt(m.group(3));
            return major * 1_000_000 + minor * 1_000 + patch;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(), 0);
            focus.clearFocus();
        }
    }

    private TextView iconAction(String glyph, String desc, Runnable action) {
        TextView btn = new TextView(this);
        btn.setText(glyph);
        btn.setTextSize(19);
        btn.setTextColor(WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setContentDescription(desc);
        btn.setPadding(dp(10), dp(8), dp(10), dp(8));
        btn.setOnClickListener(v -> action.run());
        return btn;
    }

    private TextView overflowAction(Consumer<View> onClick) {
        TextView btn = new TextView(this);
        btn.setText("⋮");
        btn.setTextSize(20);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setContentDescription("More options");
        btn.setPadding(dp(10), dp(8), dp(12), dp(8));
        btn.setOnClickListener(onClick::accept);
        return btn;
    }

    private View space(int dpHeight) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(dpHeight)));
        return v;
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

    private LinearLayout.LayoutParams bubbleLayout(boolean mine) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.gravity = mine ? Gravity.END : Gravity.START;
        params.setMargins(mine ? dp(44) : 0, dp(3), mine ? 0 : dp(44), dp(3));
        return params;
    }

    private TextView label(String text, int size, int color) {
        return label(text, size, color, false);
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, dp(1), 0, dp(1));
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
        view.setTextColor(WA_INK);
        view.setHintTextColor(WA_MUTED);
        view.setTextSize(15);
        view.setPadding(dp(13), dp(9), dp(13), dp(9));
        view.setMinHeight(dp(46));
        view.setBackground(shape(0xfff5f7f8, 12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        view.setLayoutParams(params);
        return view;
    }

    private Button waButton(String label, boolean primary, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setMinHeight(dp(46));
        button.setTextColor(primary ? WHITE : WA_TEAL);
        button.setBackgroundTintList(ColorStateList.valueOf(primary ? WA_TEAL : WA_TEAL_LIGHT));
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

    private static String formatExpiryShort(long expiresAt) {
        long ms = expiresAt - System.currentTimeMillis();
        if (ms <= 0) return "Expired";
        long d = ms / 86400000;
        long h = (ms % 86400000) / 3600000;
        long m = Math.max(1, (ms % 3600000) / 60000);
        if (d > 0) return d + "d " + h + "h";
        if (h > 0) return h + "h " + m + "m";
        return m + "m";
    }

    private void copyText(String label, String text) {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            toast(label + " copied.");
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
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
        return "Couldn’t reach Husky. Check your connection and try again.";
    }

    private void showError(Exception error) {
        if (status != null) {
            status.setVisibility(View.VISIBLE);
            status.setText(errorMessage(error));
        } else {
            toast(errorMessage(error));
        }
    }

    private void showErrorToast(Exception error) {
        toast(errorMessage(error));
    }

    private interface Request { JSONObject execute() throws Exception; }

    private void run(Request request, Consumer<JSONObject> success, Consumer<Exception> failure) {
        if (busy || destroyed) return;
        int version = viewVersion;
        busy = true;
        if (status != null) {
            status.setVisibility(View.VISIBLE);
            status.setText("Working…");
        }
        requests.execute(() -> {
            try {
                JSONObject data = request.execute();
                main.post(() -> {
                    busy = false;
                    if (destroyed || viewVersion != version) return;
                    if (status != null) {
                        status.setText("");
                        status.setVisibility(View.GONE);
                    }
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
