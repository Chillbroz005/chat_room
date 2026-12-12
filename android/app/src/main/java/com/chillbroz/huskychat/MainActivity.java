package com.chillbroz.huskychat;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;
import android.text.util.Linkify;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.window.OnBackInvokedDispatcher;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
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
    private static final int WA_TEAL = 0xff00a884;
    // White button labels need a darker surface than the accent color.
    private static final int PRIMARY_BUTTON = 0xff008069;
    private static final int WA_TEAL_DARK = 0xff0b141a;
    private static final int WA_TEAL_LIGHT = 0xff202c33;
    private static final int WA_WALLPAPER = 0xff0b141a;
    private static final int WA_OUTGOING = 0xff005c4b;
    private static final int WA_INCOMING = 0xff202c33;
    private static final int WA_EVENT_PILL = 0xff182229;
    private static final int WA_INK = 0xffe9edef;
    private static final int WA_MUTED = 0xff8696a0;
    private static final int WA_DIVIDER = 0xff1f2c34;
    private static final int WA_DANGER = 0xfff15c6d;
    private static final int WA_FAB = 0xff25d366;
    private static final int WHITE = Color.WHITE;
    private static final int[] AVATAR_COLORS = {
        0xff008069, 0xff128c7e, 0xff215bb4, 0xff6b5dde, 0xffc2410c, 0xff0f766e, 0xff7c3aed
    };
    private static final String[] REACTIONS = {"👍", "❤️", "😂", "😮", "😢", "🎉"};

    private static final String[][] EMOJI_CATS = {
        {"Smileys", "😀😃😄😁😆😅😂🤣🥹😊😇🙂😉😍🥰😘😋😛😜🤪😎🥳🤩😏😒😔😢😭😤😡😱🤔🫡🤗🤭😴😷🤒🤯🤠"},
        {"People", "👋🤚🖐️✋👌🤌🤏✌️🤞🫰🤟🤘🤙👈👉👆👇👍👎✊👊👏🙌🫶🙏✍️💪👀🧠👦👧🧑👨👩"},
        {"Animals", "🐶🐱🐭🐹🐰🦊🐻🐼🐨🐯🦁🐮🐷🐸🐵🙈🙉🙊🐔🐧🐦🦆🦉🐺🐴🦄🐝🦋🐢🐍🐙🐬🐳🦈🐊"},
        {"Food", "🍏🍎🍊🍋🍌🍉🍇🍓🍒🍑🥭🍍🥝🍅🥑🥦🌶️🌽🥕🥐🍞🧀🥚🍔🍟🍕🌮🌯🍜🍣🍰🎂🍩🍪☕🍺🥂"},
        {"Travel", "🚗🚕🚌🏎️🚓🚑🚒🚲🛵🏍️✈️🚀🛸⛵🚢🏠🏡🏢🏥🏫🏰🗽🗼🌍🌙⭐☀️🌈⚡🔥💧🌊"},
        {"Symbols", "❤️🧡💛💚💙💜🖤🤍💔❤️‍🔥💕💞💓💗💖💘💝💯💢💥💫✅❌⚠️❓❗🎵🎶🔔🔒🔑🎉🎊🏆"}
    };

    private final ExecutorService requests = Executors.newCachedThreadPool();
    private final Handler main = new Handler(Looper.getMainLooper());
    private HuskyApi api;
    private PolicyDocuments policies;

    private LinearLayout root;
    private TextView status;
    private TextView roomSubtitle;
    private TextView topUsernameBtn;
    private TextView settingsActionBtn;
    private TextView mutedBanner;
    private LinearLayout replyBanner;
    private TextView replyBannerText;
    private ScrollView thread;
    private LinearLayout messages;
    private EditText composer;
    private Button sendButton;

    // Inline WhatsApp-style Emoji / GIF / Sticker drawer
    private LinearLayout pickerDrawer;
    private LinearLayout pickerBody;
    private EditText mediaSearchInput;
    private LinearLayout mediaSearchRow;
    private String activePickerMode = "emoji"; // "emoji", "gif", "sticker"
    private int activeEmojiCat = 0;
    private String cachedGiphyKey = "";

    private static final String[] ACCOUNT_AVATARS = {"🐺", "🐼", "🦊", "🐯", "🐸", "🐨", "🐙", "🚀", "🌟", "🎧", "👾", "🐧"};

    private boolean isDarkMode() {
        String mode = getPreferences(MODE_PRIVATE).getString("theme_mode", "dark");
        if ("light".equals(mode)) return false;
        if ("system".equals(mode)) {
            int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return night == Configuration.UI_MODE_NIGHT_YES;
        }
        return true;
    }

    private int cHome() { return isDarkMode() ? 0xff0b1014 : Color.WHITE; }
    private int cHomeSearch() { return isDarkMode() ? 0xff23282c : 0xfff0f2f5; }
    private int cHomeMuted() { return isDarkMode() ? 0xffadb5bb : 0xff52616b; }
    private int cNavPill() { return isDarkMode() ? 0xff073e30 : 0xffd6f9d9; }
    private int cNavIcon() { return isDarkMode() ? 0xffb5ffca : 0xff075e45; }

    private int cBg() { return isDarkMode() ? 0xff0b141a : 0xffefeae2; }
    private int cBar() { return isDarkMode() ? 0xff0b141a : 0xff008069; }
    private int cCard() { return isDarkMode() ? 0xff202c33 : Color.WHITE; }
    private int cOutgoing() { return isDarkMode() ? 0xff005c4b : 0xffd9fdd3; }
    private int cEvent() { return isDarkMode() ? 0xff182229 : 0xffe1f3fb; }
    private int cInk() { return isDarkMode() ? 0xffe9edef : 0xff111b21; }
    private int cMuted() { return isDarkMode() ? 0xffc2ccd2 : 0xff4d5d67; }
    private int cDivider() { return isDarkMode() ? 0xff1f2c34 : 0xffe9edef; }
    private int cHeaderSub() { return isDarkMode() ? 0xffc2ccd2 : 0xffd9fdd3; }
    private int cAccent() { return isDarkMode() ? 0xff4adba8 : 0xff006b55; }
    private int cDanger() { return isDarkMode() ? 0xffffa5ae : 0xffa32438; }
    private int cDangerSurface() { return isDarkMode() ? 0xff401d26 : 0xfffff2f2; }
    private int cLink() { return isDarkMode() ? 0xff8ed5ff : 0xff005a8d; }

    private String userAvatar = "";
    private String username = "";
    private boolean signedInAccount;
    private String roomId;
    private String roomAdminKey = "";
    private String myRole = "member";
    private boolean amCreator;
    private String myDisplayName = "";
    private long replyToId = 0;
    private String rendered = "";
    private final Map<Long, View> messageViews = new HashMap<>();
    private final Map<Long, String> messageViewKeys = new HashMap<>();
    private View pendingSendView;
    private boolean sending;
    private long messageMutationVersion;
    private JSONObject currentThread;
    private JSONArray cachedRooms = new JSONArray();
    private final Map<String,Long> readSubmitted = new HashMap<>();
    private final Set<String> readInFlight = new HashSet<>();
    private String roomFilter = "";
    private int activeRoomTab = 0; // 0 = All Rooms, 1 = My Rooms, 2 = Archived
    private long lastArchiveTapMs = 0;
    private String pendingSharedText = "";
    private String pendingNotificationRoom = "";
    private boolean busy;
    private boolean refreshing;
    private boolean visible;
    private boolean destroyed;
    private boolean showingAccountForm;
    private boolean roomsVisible;
    private boolean appUnlocked;
    private boolean wasBackgrounded;
    private static final int REQ_RINGTONE = 901;
    private final Set<Long> notificationMessageIds = new HashSet<>();
    private boolean notificationBaselineReady;
    private Ringtone foregroundAlert;
    private boolean checkedUpdates;
    private int viewVersion;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (roomId == null || (!visible && HuskyPush.registered(MainActivity.this, roomId))) return;
            refreshChat();
            main.postDelayed(this, visible ? 4000 : 7000);
        }
    };

    private static boolean isEmulator() {
        return Build.FINGERPRINT.startsWith("generic")
            || Build.FINGERPRINT.startsWith("unknown")
            || Build.MODEL.contains("google_sdk")
            || Build.MODEL.contains("Emulator")
            || Build.MODEL.contains("Android SDK built for x86")
            || Build.HARDWARE.contains("ranchu")
            || Build.HARDWARE.contains("goldfish")
            || Build.PRODUCT.contains("sdk_gphone");
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!isEmulator()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        policies = new PolicyDocuments(this);
        if (Build.VERSION.SDK_INT >= 33) {
            if (!isEmulator()) setRecentsScreenshotEnabled(false);
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::navigateBack);
        }
        getPreferences(MODE_PRIVATE).edit().remove("adult_18_confirmed").apply();
        handleIncomingIntent(getIntent());
        if (isAppLockEnabled() && !appUnlocked) {
            showAppLockScreen(() -> {
                appUnlocked = true;
                openHusky();
                ensureNotificationPermission(false);
                checkForUpdates(true);
            });
        } else {
            appUnlocked = true;
            openHusky();
            ensureNotificationPermission(false);
            checkForUpdates(true);
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_RINGTONE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            getPreferences(MODE_PRIVATE).edit()
                .putString("notif_sound_uri", uri == null ? "" : uri.toString())
                .putInt("notif_sound_generation", getPreferences(MODE_PRIVATE).getInt("notif_sound_generation", 0) + 1)
                .apply();
            ensureMessageChannel();
            if (uri != null) playNotificationSound();
            toast(uri == null ? "Notification sound set to Silent." : "Notification sound updated.");
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent != null && intent.hasExtra("notification_room")) {
            String code = intent.getStringExtra("notification_room");
            intent.removeExtra("notification_room");
            if (code != null && code.matches("[A-Z0-9]{6}")) {
                pendingNotificationRoom = code;
                if (api != null && root != null && !busy && (!isAppLockEnabled() || appUnlocked)) {
                    pendingNotificationRoom = "";
                    if (!code.equals(roomId)) joinRoom(code, "", signedInAccount ? username : "");
                }
            }
        }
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
        HuskyPush.visibleRoom = roomId == null ? "" : roomId;
        HuskyPush.visibleListener = code -> main.post(() -> {
            if (visible && code.equals(roomId)) refreshChat();
            else if (visible && roomsVisible) renderRoomsList();
        });
        if (wasBackgrounded && isAppLockEnabled()) {
            wasBackgrounded = false;
            appUnlocked = false;
            showAppLockScreen(() -> {
                appUnlocked = true;
                if (roomId != null) scheduleRefresh();
                else openHusky();
            });
            return;
        }
        wasBackgrounded = false;
        scheduleRefresh();
        if (api != null && roomsVisible && root != null) fetchRooms();
    }

    @Override protected void onStop() {
        visible = false;
        HuskyPush.visibleRoom = "";
        HuskyPush.visibleListener = null;
        wasBackgrounded = true;
        if (roomId == null || HuskyPush.registered(this, roomId)) main.removeCallbacks(refresh);
        super.onStop();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        main.removeCallbacksAndMessages(null);
        if (foregroundAlert != null) foregroundAlert.stop();
        requests.shutdownNow();
        super.onDestroy();
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (Build.VERSION.SDK_INT < 33 && keyCode == KeyEvent.KEYCODE_BACK && !event.isCanceled()) {
            navigateBack();
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    private void navigateBack() {
        if (pickerDrawer != null && pickerDrawer.getVisibility() == View.VISIBLE) {
            pickerDrawer.setVisibility(View.GONE);
            return;
        }
        if (roomId != null) {
            busy = false;
            leaveRoom(false);
            return;
        }
        if (busy) return;
        if (showingAccountForm) showAccountOptions();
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
        simpleScreen("Husky", "");
        runSilent(() -> api.request("GET", "account", null), data -> {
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
        card.setBackground(shape(cCard(), 16));
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.addView(label("Welcome to Husky", 20, cInk(), true));
        card.addView(label("Sign in to keep your username across devices, or continue as a guest.", 14, cMuted()));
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
        card.setBackground(shape(cCard(), 16));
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
        card.addView(waButton("Back", false, () -> { if (!busy) { if (hasGuestAccepted()) showSettings(); else showAccountOptions(); } }));
        root.addView(card);
    }

    private void signedIn(JSONObject account) {
        username = account.optString("username");
        userAvatar = account.optString("avatar", "");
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
        box.setTextColor(cInk());
        box.setMinHeight(dp(48));
        return box;
    }

    private void showPolicyAcceptance(boolean guestMode) {
        simpleScreen("Review Husky’s rules", "Read and accept before joining chats");
        LinearLayout card = column();
        card.setBackground(shape(cCard(), 16));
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
        roomsVisible=true;
        String profile=accountKey();
        if(!profile.equals(getPreferences(MODE_PRIVATE).getString("room_profile",""))) {
            cachedRooms=new JSONArray();
            getPreferences(MODE_PRIVATE).edit().remove("push_rooms").remove("push_registered_rooms").apply();
        }
        getPreferences(MODE_PRIVATE).edit().putString("room_profile",profile).putString("push_account_key",profile).apply();
        HuskyPush.visibleRoom="";
        roomId = null;
        roomAdminKey = "";
        myRole = "member";
        amCreator = false;
        replyToId = 0;
        currentThread = null;
        pickerDrawer = null;
        main.removeCallbacks(refresh);
        viewVersion++;
        showingAccountForm = false;
        busy = false;
        hideKeyboard();

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(cHome());

        LinearLayout page = column();
        frame.addView(page, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout topBar = column();
        topBar.setBackgroundColor(cHome());

        LinearLayout headerRow = row();
        LinearLayout titleCol = column();
        TextView brand = label("Husky", 28, cInk(), true);
        String homeName = signedInAccount ? "@" + username : (myDisplayName.isEmpty() ? "Guest" : myDisplayName);
        TextView sub = label(homeName, 13, cHomeMuted());
        LinearLayout brandRow=row();
        ImageView brandMark=new ImageView(this);brandMark.setImageResource(R.drawable.ic_husky);
        brandMark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams markLp=new LinearLayout.LayoutParams(dp(34),dp(34));markLp.rightMargin=dp(10);
        brandRow.addView(brandMark,markLp);brandRow.addView(brand);
        titleCol.addView(brandRow);
        titleCol.addView(sub);
        headerRow.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        TextView joinPill = label("Join", 14, cAccent(), true);
        joinPill.setBackground(shape(cHomeSearch(), 20));
        joinPill.setMinHeight(dp(44));
        joinPill.setGravity(Gravity.CENTER);
        joinPill.setPadding(dp(14), dp(7), dp(14), dp(7));
        LinearLayout.LayoutParams jpLp = new LinearLayout.LayoutParams(-2, -2);
        jpLp.rightMargin = dp(4);
        jpLp.gravity = Gravity.CENTER_VERTICAL;
        joinPill.setOnClickListener(v -> { if (!busy) showJoinDialog("", false); });
        headerRow.addView(joinPill, jpLp);
        TextView homeMenuBtn = overflowAction(anchor -> {
            PopupMenu menu = new PopupMenu(this, anchor);
            menu.getMenu().add(0, 1, 0, "Settings");
            menu.getMenu().add(0, 2, 1, "Refresh rooms");
            menu.getMenu().add(0, 3, 2, "Open in browser");
            menu.getMenu().add(0, 4, 3, signedInAccount ? "Account" : "Sign in / Sign up");
            menu.getMenu().add(0, 5, 4, "Check for updates");
            menu.getMenu().add(0, 6, 5, "Privacy & safety");
            if (signedInAccount) menu.getMenu().add(0, 7, 6, "Sign out");
            menu.setOnMenuItemClickListener(item -> {
                switch (item.getItemId()) {
                    case 1 -> showSettings();
                    case 2 -> fetchRooms();
                    case 3 -> openInBrowser(api.host() + "/");
                    case 4 -> { if (signedInAccount) showSettings(); else showAccountOptions(); }
                    case 5 -> checkForUpdates(false);
                    case 6 -> showPolicyMenu();
                    case 7 -> signOut();
                }
                return true;
            });
            menu.show();
        });
        homeMenuBtn.setTextSize(30);
        homeMenuBtn.setTextColor(cInk());
        headerRow.addView(homeMenuBtn);
        topBar.addView(headerRow);

        // Inline WhatsApp-style Search Box
        EditText searchInput = field("Search rooms or code", InputType.TYPE_CLASS_TEXT, 48);
        searchInput.setBackground(shape(cHomeSearch(), 28));
        searchInput.setTextSize(17);
        searchInput.setTextColor(cInk());
        searchInput.setHintTextColor(cHomeMuted());
        searchInput.setMinHeight(dp(52));
        searchInput.setPadding(dp(20), dp(10), dp(20), dp(10));
        android.graphics.drawable.Drawable searchIcon = getDrawable(R.drawable.ic_search_rooms).mutate();
        searchIcon.setTint(cHomeMuted());
        searchIcon.setBounds(0, 0, dp(22), dp(22));
        searchInput.setCompoundDrawablesRelative(searchIcon, null, null, null);
        searchInput.setCompoundDrawablePadding(dp(12));
        ((LinearLayout.LayoutParams) searchInput.getLayoutParams()).topMargin = dp(16);
        searchInput.setText(roomFilter);
        topBar.addView(searchInput);
        page.addView(topBar);

        status = label("", 13, cDanger());
        status.setPadding(dp(16), dp(4), dp(16), dp(2));
        status.setVisibility(View.GONE);
        page.addView(status);

        if (!pendingSharedText.isEmpty()) {
            LinearLayout shareHint = row();
            shareHint.setBackgroundColor(cCard());
            shareHint.setPadding(dp(14), dp(8), dp(10), dp(8));
            TextView hintText = label("Shared text ready — tap a room to send it", 13, cAccent(), true);
            shareHint.addView(hintText, new LinearLayout.LayoutParams(0, -2, 1));
            TextView clearShare = label("✕", 15, cMuted(), true);
            clearShare.setPadding(dp(8), dp(2), dp(8), dp(2));
            clearShare.setOnClickListener(v -> { pendingSharedText = ""; shareHint.setVisibility(View.GONE); });
            shareHint.addView(clearShare);
            page.addView(shareHint);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(8), 0, 0);
        root = column();
        root.setPadding(0, 0, 0, dp(88));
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

        // Bottom Navigation: All Rooms | My Rooms | Archived
        LinearLayout bottomNav = row();
        bottomNav.setBackgroundColor(cHome());
        bottomNav.setPadding(dp(6), dp(8), dp(6), dp(8));
        String[] tabNames = {"All rooms", "My rooms", "Archived"};
        TextView[] tabViews = new TextView[3];
        LinearLayout[] tabButtons = new LinearLayout[3];
        ImageView[] tabIcons = new ImageView[3];
        int[] navIcons = {R.drawable.ic_rooms_nav, R.drawable.ic_my_rooms_nav, R.drawable.ic_archive_nav};
        for (int t = 0; t < 3; t++) {
            final int tabIdx = t;
            LinearLayout tabButton = column();
            tabButton.setGravity(Gravity.CENTER);
            tabButton.setMinimumHeight(dp(64));
            tabButton.setContentDescription(tabNames[t]);
            tabButton.setSelected(t == activeRoomTab);
            ImageView icon = new ImageView(this);
            icon.setImageResource(navIcons[t]);
            icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            icon.setPadding(dp(15), dp(4), dp(15), dp(4));
            icon.setImageTintList(ColorStateList.valueOf(t == activeRoomTab ? cNavIcon() : cInk()));
            icon.setBackground(shape(t == activeRoomTab ? cNavPill() : Color.TRANSPARENT, 18));
            tabButton.addView(icon, new LinearLayout.LayoutParams(dp(60), dp(32)));
            TextView tv = label(tabNames[t], 13, cInk(), t == activeRoomTab);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(4), dp(5), dp(4), 0);
            tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tabButton.addView(tv);
            tabButtons[t] = tabButton;
            tabIcons[t] = icon;
            tabButton.setOnClickListener(v -> {
                if (tabIdx == 2) {
                    long nowMs = System.currentTimeMillis();
                    if (activeRoomTab != 2 && nowMs - lastArchiveTapMs > 450) {
                        lastArchiveTapMs = nowMs;
                        return;
                    }
                    lastArchiveTapMs = 0;
                }
                activeRoomTab = tabIdx;
                for (int k = 0; k < 3; k++) {
                    tabViews[k].setTextColor(cInk());
                    tabButtons[k].setSelected(k == activeRoomTab);
                    tabIcons[k].setImageTintList(ColorStateList.valueOf(k == activeRoomTab ? cNavIcon() : cInk()));
                    tabViews[k].setTypeface(k == activeRoomTab ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                    tabIcons[k].setBackground(shape(k == activeRoomTab ? cNavPill() : Color.TRANSPARENT, 18));
                }
                renderRoomsList();
            });
            tabViews[t] = tv;
            bottomNav.addView(tabButton, new LinearLayout.LayoutParams(0, -2, 1));
        }
        page.addView(bottomNav);

        ImageView fab = new ImageView(this);
        fab.setImageResource(R.drawable.ic_create_room);
        fab.setImageTintList(ColorStateList.valueOf(0xff052e1a));
        fab.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        fab.setPadding(dp(15), dp(15), dp(15), dp(15));
        fab.setContentDescription("Create room");
        fab.setBackground(shape(0xff00d665, 17));
        fab.setElevation(dp(6));
        fab.setOnClickListener(v -> { if (!busy) showCreateRoomDialog(); });
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(dp(58), dp(58), Gravity.BOTTOM | Gravity.END);
        fabLp.setMargins(0, 0, dp(16), dp(96));
        frame.addView(fab, fabLp);

        applyEdgeToEdgeInsets(frame, topBar, 14, 10, 14, 10);
        getWindow().setStatusBarColor(cHome());
        getWindow().setNavigationBarColor(cHome());
        getWindow().getDecorView().setSystemUiVisibility(isDarkMode() ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        setContentView(frame);
        frame.requestApplyInsets();
        if (!pendingNotificationRoom.isEmpty()) {
            String code = pendingNotificationRoom;
            pendingNotificationRoom = "";
            joinRoom(code, "", signedInAccount ? username : "");
        } else {
            if (cachedRooms.length() > 0) renderRoomsList();
            fetchRooms();
        }
    }

    private void fetchRooms() {
        runSilent(() -> api.request("GET", "rooms", null), data -> {
            cachedRooms = data.optJSONArray("rooms");
            if (cachedRooms == null) cachedRooms = new JSONArray();
            for(int i=0;i<cachedRooms.length();i++){
                JSONObject row=cachedRooms.optJSONObject(i);if(row==null)continue;
                RoomState.reconcile(this,row);
                if(row.optBoolean("isJoined")&&RoomState.readPosition(this,row.optString("id"))>row.optLong("lastReadId"))
                    markRoomRead(row.optString("id"),RoomState.readPosition(this,row.optString("id")));
            }
            HuskyPush.sync(this,api);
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

    private Set<String> archivedRooms() {
        return getPreferences(MODE_PRIVATE).getStringSet("archived:" + accountKey(), Set.of());
    }

    private void toggleArchiveRoom(String code, boolean archive) {
        Set<String> updated = new HashSet<>(archivedRooms());
        if (archive) updated.add(code);
        else updated.remove(code);
        getPreferences(MODE_PRIVATE).edit().putStringSet("archived:" + accountKey(), updated).apply();
        toast(archive ? "Room archived (double tap Archived tab to view)" : "Room unarchived");
        renderRoomsList();
    }

    private void renderRoomsList() {
        if (root == null || roomId != null || !roomsVisible) return;
        root.removeAllViews();
        Set<String> archived = archivedRooms();
        int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        int shown = 0;
        java.util.List<JSONObject> ordered=new java.util.ArrayList<>();
        for(int i=0;i<cachedRooms.length();i++)if(cachedRooms.optJSONObject(i)!=null)ordered.add(cachedRooms.optJSONObject(i));
        ordered.sort((left,right)->RoomRules.compare(
            RoomState.pinned(this,left.optString("id")),RoomState.activity(this,left.optString("id"),left.optLong("lastActivityAt",left.optLong("createdAt"))),left.optLong("createdAt"),left.optString("id"),
            RoomState.pinned(this,right.optString("id")),RoomState.activity(this,right.optString("id"),right.optLong("lastActivityAt",right.optLong("createdAt"))),right.optLong("createdAt"),right.optString("id")));
        for (JSONObject room : ordered) {
            if (room == null) continue;
            String code = room.optString("id");
            String name = room.optString("name", code);
            String creator = room.optString("creatorName", "Guest");
            boolean isArchived = archived.contains(code);
            boolean isYourRoom = room.optBoolean("isYourRoom");
            if (activeRoomTab == 0 && isArchived) continue;
            if (activeRoomTab == 1 && (isArchived || !isYourRoom)) continue;
            if (activeRoomTab == 2 && !isArchived) continue;
            if (!roomFilter.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(roomFilter)
                && !code.toLowerCase(Locale.ROOT).contains(roomFilter)
                && !creator.toLowerCase(Locale.ROOT).contains(roomFilter)) continue;

            boolean locked = room.optBoolean("hasPassword");
            int membersCount = room.optInt("memberCount");
            int onlineCount = room.optInt("onlineCount");
            long expiresAt = room.optLong("expiresAt");

            LinearLayout item = row();
            item.setPadding(dp(14), dp(13), dp(14), dp(13));
            item.setMinimumHeight(dp(86));
            item.setBackgroundColor(cHome());

            TextView avatar = new TextView(this);
            String initials = name.isEmpty() ? "H" : name.substring(0, 1).toUpperCase(Locale.ROOT);
            avatar.setText(initials);
            avatar.setTextSize(19);
            avatar.setTypeface(Typeface.DEFAULT_BOLD);
            avatar.setTextColor(WHITE);
            avatar.setGravity(Gravity.CENTER);
            int avatarColor = AVATAR_COLORS[Math.abs(code.hashCode()) % AVATAR_COLORS.length];
            avatar.setBackground(shape(avatarColor, 26));
            LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(52), dp(52));
            avLp.rightMargin = dp(12);
            item.addView(avatar, avLp);

            LinearLayout mid = column();
            String titleLine = name + (locked ? "  🔒" : "") + (RoomState.muted(this,code) ? "  🔕" : "") + (RoomState.pinned(this,code) ? "  📌" : "");
            TextView nameView = label(titleLine, 17, cInk(), true);
            nameView.setSingleLine(false);
            mid.addView(nameView);

            String meta = (isYourRoom ? "Your room · " : "By " + creator + " · ")
                + onlineCount + "/" + membersCount + " online";
            TextView metaView = label(meta, 14, cHomeMuted());
            metaView.setPadding(0, dp(4), 0, 0);
            metaView.setSingleLine(false);
            mid.addView(metaView);
            String latestBody=RoomState.body(this,code);
            if(!latestBody.isEmpty()){
                TextView preview=label(RoomState.preview(this,code)?latestBody:"Message received",14,cHomeMuted());
                preview.setMaxLines(2);preview.setEllipsize(TextUtils.TruncateAt.END);mid.addView(preview);
            }
            item.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));

            LinearLayout right = column();
            right.setGravity(Gravity.END);
            right.setPadding(dp(12), 0, 0, 0);
            boolean expiring=expiresAt-System.currentTimeMillis()<3600000;
            TextView expiryView=label("Expires in "+formatExpiryShort(expiresAt),12,expiring?cDanger():cHomeMuted());
            expiryView.setContentDescription("Room expires in "+formatExpiryShort(expiresAt));
            right.addView(expiryView);
            int unread=RoomState.unread(this,code);
            if(unread>0){
                TextView badge=label(unread>99?"99+":String.valueOf(unread),12,0xff052e1a,true);
                badge.setContentDescription(unread+" unread messages");badge.setGravity(Gravity.CENTER);
                badge.setMinWidth(dp(26));badge.setMinHeight(dp(26));badge.setPadding(dp(6),dp(2),dp(6),dp(2));
                badge.setBackground(shape(WA_FAB,14));right.addView(badge);
            }
            TextView codePill = label(code, 11, cAccent(), true);
            codePill.setBackgroundColor(Color.TRANSPARENT);
            codePill.setPadding(0, dp(5), 0, 0);
            right.addView(codePill);
            item.addView(right);

            item.setOnClickListener(v -> {
                if (busy) return;
                if (locked && !isYourRoom && !room.optBoolean("isJoined")) showJoinDialog(code, true);
                else joinRoom(code, "", signedInAccount ? username : "");
            });
            item.setOnLongClickListener(v -> { showRoomActions(room); return true; });
            item.setOnTouchListener(new View.OnTouchListener() {
                float downX, downY;
                boolean swiping;
                @Override public boolean onTouch(View v, MotionEvent ev) {
                    switch (ev.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN -> { downX = ev.getRawX(); downY = ev.getRawY(); swiping = false; }
                        case MotionEvent.ACTION_MOVE -> {
                            float dx = ev.getRawX() - downX, dy = ev.getRawY() - downY;
                            if (!swiping && dx > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                                swiping = true;
                                v.getParent().requestDisallowInterceptTouchEvent(true);
                            }
                            if (swiping) {
                                v.setTranslationX(Math.max(0f, Math.min(dp(80), dx)));
                                return true;
                            }
                        }
                        case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (swiping) {
                                boolean trigger = v.getTranslationX() >= dp(48);
                                v.animate().translationX(0f).setDuration(140).start();
                                v.getParent().requestDisallowInterceptTouchEvent(false);
                                if (trigger && ev.getActionMasked() == MotionEvent.ACTION_UP) {
                                    toggleArchiveRoom(code, !isArchived);
                                }
                                return true;
                            }
                        }
                    }
                    return false;
                }
            });
            root.addView(item);

            View divider = new View(this);
            divider.setBackgroundColor(cDivider());
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(-1, dp(1));
            divLp.leftMargin = dp(74);
            root.addView(divider, divLp);
            shown++;
        }

        if (shown == 0) {
            LinearLayout empty = column();
            empty.setPadding(dp(24), dp(48), dp(24), dp(24));
            empty.setGravity(Gravity.CENTER);
            empty.addView(label(roomFilter.isEmpty() ? "No active chat rooms yet" : "No rooms match \"" + roomFilter + "\"", 16, cMuted()));
            empty.addView(space(12));
            empty.addView(waButton("Create a room", true, this::showCreateRoomDialog));
            root.addView(empty);
        }
    }

    private void markRoomRead(String code,long latest) {
        RoomState.read(this,code,latest);
        if(api==null||latest<=readSubmitted.getOrDefault(code,-1L)||!readInFlight.add(code))return;
        requests.execute(()->{
            try{api.request("POST","rooms/"+code+"/read",json("lastMessageId",latest));main.post(()->{readSubmitted.put(code,latest);readInFlight.remove(code);long next=RoomState.readPosition(this,code);if(next>latest)markRoomRead(code,next);});}
            catch(Exception error){main.post(()->readInFlight.remove(code));}
        });
    }

    private void showRoomActions(JSONObject room) {
        String code=room.optString("id");
        boolean pinned=RoomState.pinned(this,code),muted=RoomState.muted(this,code),archived=archivedRooms().contains(code);
        String[] choices={pinned?"Unpin room":"Pin room",muted?"Unmute notifications":"Mute notifications",RoomState.mentions(this,code)?"Turn off mention alerts while muted":"Notify for mentions while muted","Mark as read",archived?"Unarchive room":"Archive room"};
        new AlertDialog.Builder(this).setTitle(room.optString("name","Room")).setItems(choices,(dialog,which)->{
            switch(which){
                case 0 -> {RoomState.pin(this,code,!pinned);renderRoomsList();}
                case 1 -> {if(muted){RoomState.mute(this,code,0);renderRoomsList();}else showMuteRoom(code);}
                case 2 -> {RoomState.mentions(this,code,!RoomState.mentions(this,code));renderRoomsList();}
                case 3 -> {markRoomRead(code,Math.max(room.optLong("lastMessageId"),RoomState.latest(this,code)));renderRoomsList();}
                case 4 -> toggleArchiveRoom(code,!archived);
            }
        }).setNegativeButton("Cancel",null).show();
    }

    private void showMuteRoom(String code) {
        String[] choices={"1 hour","8 hours","Until I unmute"};
        new AlertDialog.Builder(this).setTitle("Mute notifications").setItems(choices,(dialog,which)->{
            long until=which==2?Long.MAX_VALUE:System.currentTimeMillis()+(which==0?3600000L:28800000L);
            RoomState.mute(this,code,until);renderRoomsList();
        }).setNegativeButton("Cancel",null).show();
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
                enterRoom(data, true);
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
        runSilent(() -> api.request("POST", "rooms/" + code + "/join", body, headerKey), data -> {
            JSONObject mem = data.optJSONObject("member");
            roomAdminKey = (mem != null && "admin".equals(mem.optString("role")) && headerKey != null) ? headerKey : "";
            enterRoom(data, false);
        }, this::showErrorToast);
    }

    // =========================================================================
    // WHATSAPP-STYLE CHAT ROOM SCREEN
    // =========================================================================
    private void enterRoom(JSONObject data, boolean justCreated) {
        roomsVisible=false;
        JSONObject room = data.optJSONObject("room");
        if (room == null || !room.optString("id").matches("[A-Z0-9]{6}")) {
            toast("The server did not return a valid room.");
            return;
        }
        roomId = room.optString("id");
        getPreferences(MODE_PRIVATE).edit().putString("room_profile",accountKey()).apply();
        RoomState.reconcile(this,room);
        HuskyPush.visibleRoom = roomId;
        getPreferences(MODE_PRIVATE).edit().putString("push_account_key", accountKey()).apply();
        HuskyPush.activate(this, api, roomId);
        JSONObject mem = data.optJSONObject("member");
        if (mem != null) {
            myRole = mem.optString("role", "member");
            amCreator = mem.optBoolean("isCreator");
            myDisplayName = mem.optString("displayName", username);
        } else if (justCreated) {
            myRole = "admin";
            amCreator = true;
            myDisplayName = data.optString("creatorName", username);
        }
        rendered = "";
        messageViews.clear();
        messageViewKeys.clear();
        pendingSendView = null;
        sending = false;
        notificationMessageIds.clear();
        notificationBaselineReady = false;
        currentThread = null;
        replyToId = 0;
        viewVersion++;
        hideKeyboard();

        LinearLayout page = column();
        page.setBackgroundColor(cBg());

        // WhatsApp Chat Top Bar (no back/leave arrow — use system Back or Leave in ⋮)
        LinearLayout topBar = column();
        topBar.setBackgroundColor(cBar());
        LinearLayout chatHeader = row();
        topBar.addView(chatHeader);

        String roomName = room.optString("name", roomId);
        TextView avatar = new TextView(this);
        avatar.setText(roomName.isEmpty() ? "H" : roomName.substring(0, 1).toUpperCase(Locale.ROOT));
        avatar.setTextSize(16);
        avatar.setTypeface(Typeface.DEFAULT_BOLD);
        avatar.setTextColor(WHITE);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(shape(AVATAR_COLORS[Math.abs(roomId.hashCode()) % AVATAR_COLORS.length], 19));
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        avLp.rightMargin = dp(10);
        chatHeader.addView(avatar, avLp);

        LinearLayout titleCol = column();
        TextView titleView = label(roomName, 17, WHITE, true);
        titleView.setSingleLine();
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        roomSubtitle = label("Room " + roomId, 14, cHeaderSub());
        roomSubtitle.setSingleLine(false);
        titleCol.addView(titleView);
        titleCol.addView(roomSubtitle);
        titleCol.setOnClickListener(v -> showRoomInfoDialog());
        chatHeader.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        topUsernameBtn = label(myDisplayName + " ↻", 14, cAccent(), true);
        topUsernameBtn.setBackground(shape(cCard(), 12));
        topUsernameBtn.setPadding(dp(9), dp(5), dp(9), dp(5));
        topUsernameBtn.setSingleLine(false);
        topUsernameBtn.setMinHeight(dp(48));
        topUsernameBtn.setGravity(Gravity.CENTER_VERTICAL);
        topUsernameBtn.setContentDescription("Change your username");
        topUsernameBtn.setOnClickListener(v -> regenerateUsername());
        LinearLayout.LayoutParams unLp = new LinearLayout.LayoutParams(-1, -2);
        unLp.topMargin = dp(8);
        topBar.addView(topUsernameBtn, unLp);

        settingsActionBtn = iconAction("⚙", "Room settings", this::showRoomSettingsDialog);
        settingsActionBtn.setVisibility("admin".equals(myRole) ? View.VISIBLE : View.GONE);
        chatHeader.addView(settingsActionBtn);
        chatHeader.addView(overflowAction(anchor -> {
            PopupMenu menu = new PopupMenu(this, anchor);
            menu.getMenu().add(0, 1, 0, "Edit my username");
            menu.getMenu().add(0, 2, 1, "People here");
            menu.getMenu().add(0, 3, 2, "Room info & rules");
            menu.getMenu().add(0, 4, 3, "Share invite");
            menu.getMenu().add(0, 5, 4, "Open in browser");
            if ("admin".equals(myRole)) menu.getMenu().add(0, 6, 5, "Room settings");
            menu.getMenu().add(0, 7, 6, "Leave room");
            menu.setOnMenuItemClickListener(item -> {
                switch (item.getItemId()) {
                    case 1 -> showRenameDialog();
                    case 2 -> showMembersDialog();
                    case 3 -> showRoomInfoDialog();
                    case 4 -> shareInvite();
                    case 5 -> openInBrowser(api.host() + "/?room=" + roomId);
                    case 6 -> showRoomSettingsDialog();
                    case 7 -> { busy = false; leaveRoom(true); }
                }
                return true;
            });
            menu.show();
        }));
        page.addView(topBar);

        status = label("", 13, cDanger());
        status.setPadding(dp(12), dp(2), dp(12), dp(2));
        status.setVisibility(View.GONE);
        page.addView(status);

        thread = new ScrollView(this);
        thread.setFillViewport(true);
        messages = column();
        messages.setPadding(dp(10), dp(10), dp(10), dp(10));
        messages.setGravity(Gravity.BOTTOM);
        thread.addView(messages);
        page.addView(thread, new LinearLayout.LayoutParams(-1, 0, 1));

        mutedBanner = label("You are muted by an admin. You can still read messages.", 13, cDanger());
        mutedBanner.setBackgroundColor(cDangerSurface());
        mutedBanner.setPadding(dp(14), dp(8), dp(14), dp(8));
        mutedBanner.setVisibility(View.GONE);
        page.addView(mutedBanner);

        replyBanner = row();
        replyBanner.setBackgroundColor(cCard());
        replyBanner.setPadding(dp(12), dp(6), dp(8), dp(6));
        replyBanner.setVisibility(View.GONE);
        View replyAccent = new View(this);
        replyAccent.setBackgroundColor(WA_TEAL);
        LinearLayout.LayoutParams accLp = new LinearLayout.LayoutParams(dp(4), dp(28));
        accLp.rightMargin = dp(8);
        replyBanner.addView(replyAccent, accLp);
        replyBannerText = label("", 13, cInk());
        replyBannerText.setSingleLine();
        replyBannerText.setEllipsize(TextUtils.TruncateAt.END);
        replyBanner.addView(replyBannerText, new LinearLayout.LayoutParams(0, -2, 1));
        TextView cancelReply = label("✕", 16, cMuted(), true);
        cancelReply.setPadding(dp(10), dp(4), dp(10), dp(4));
        cancelReply.setOnClickListener(v -> clearReply());
        replyBanner.addView(cancelReply);
        page.addView(replyBanner);

        // WhatsApp Bottom Composer Bar
        LinearLayout composerBar = row();
        composerBar.setPadding(dp(8), dp(6), dp(8), dp(6));
        composerBar.setBackgroundColor(cBg());

        LinearLayout pill = row();
        pill.setBackground(shape(cCard(), 24));
        pill.setPadding(dp(8), dp(2), dp(8), dp(2));

        TextView emojiBtn = new TextView(this);
        emojiBtn.setText("☺");
        emojiBtn.setTextSize(21);
        emojiBtn.setTextColor(cMuted());
        emojiBtn.setPadding(dp(6), dp(6), dp(4), dp(6));
        emojiBtn.setOnClickListener(v -> togglePicker("emoji"));
        pill.addView(emojiBtn);

        TextView gifBtn = label("GIF", 12, cAccent(), true);
        gifBtn.setBackground(shape(cCard(), 8));
        gifBtn.setPadding(dp(7), dp(4), dp(7), dp(4));
        gifBtn.setOnClickListener(v -> togglePicker("gif"));
        pill.addView(gifBtn);

        composer = new EditText(this);
        composer.setHint("Message");
        composer.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        composer.setMaxLines(4);
        composer.setFilters(new InputFilter[] {new InputFilter.LengthFilter(255)});
        composer.setTextColor(cInk());
        composer.setHintTextColor(cMuted());
        composer.setTextSize(16);
        composer.setBackground(null);
        composer.setPadding(dp(8), dp(10), dp(6), dp(10));
        composer.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && pickerDrawer != null) pickerDrawer.setVisibility(View.GONE);
        });
        pill.addView(composer, new LinearLayout.LayoutParams(0, -2, 1));
        composerBar.addView(pill, new LinearLayout.LayoutParams(0, -2, 1));

        sendButton = new Button(this);
        sendButton.setText("➤");
        sendButton.setTextSize(18);
        sendButton.setTextColor(WA_TEAL_DARK);
        sendButton.setBackground(shape(WA_FAB, 24));
        sendButton.setOnClickListener(v -> send());
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(dp(46), dp(46));
        sendLp.leftMargin = dp(6);
        composerBar.addView(sendButton, sendLp);
        page.addView(composerBar);

        // WhatsApp-style Bottom Emoji / GIF / Sticker Drawer
        pickerDrawer = buildPickerDrawer();
        pickerDrawer.setVisibility(View.GONE);
        page.addView(pickerDrawer, new LinearLayout.LayoutParams(-1, dp(250)));

        applyEdgeToEdgeInsets(page, topBar, 14, 8, 14, 8);
        setContentView(page);
        page.setAlpha(0f);
        page.setTranslationX(dp(24));
        page.animate().alpha(1f).translationX(0f).setDuration(170).start();
        page.requestApplyInsets();

        if (!pendingSharedText.isEmpty()) {
            composer.setText(pendingSharedText);
            composer.setSelection(pendingSharedText.length());
            pendingSharedText = "";
        }
        scheduleRefresh();
    }

    private LinearLayout buildPickerDrawer() {
        LinearLayout drawer = column();
        drawer.setBackgroundColor(cCard());

        LinearLayout tabs = row();
        tabs.setBackgroundColor(cCard());
        tabs.setPadding(dp(8), dp(6), dp(8), dp(6));

        TextView tabEmoji = label("Emoji", 13, cAccent(), true);
        tabEmoji.setPadding(dp(12), dp(6), dp(12), dp(6));
        tabEmoji.setOnClickListener(v -> switchPickerMode("emoji"));

        TextView tabGif = label("GIFs", 13, cAccent(), true);
        tabGif.setPadding(dp(12), dp(6), dp(12), dp(6));
        tabGif.setOnClickListener(v -> switchPickerMode("gif"));

        TextView tabSticker = label("Stickers", 13, cAccent(), true);
        tabSticker.setPadding(dp(12), dp(6), dp(12), dp(6));
        tabSticker.setOnClickListener(v -> switchPickerMode("sticker"));

        tabs.addView(tabEmoji);
        tabs.addView(tabGif);
        tabs.addView(tabSticker);
        tabs.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1));

        TextView closeBtn = label("✕", 16, cMuted(), true);
        closeBtn.setPadding(dp(12), dp(4), dp(12), dp(4));
        closeBtn.setOnClickListener(v -> drawer.setVisibility(View.GONE));
        tabs.addView(closeBtn);
        drawer.addView(tabs);

        mediaSearchRow = row();
        mediaSearchRow.setPadding(dp(10), dp(4), dp(10), dp(4));
        mediaSearchRow.setVisibility(View.GONE);
        mediaSearchInput = field("Search GIPHY…", InputType.TYPE_CLASS_TEXT, 50);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, -2, 1);
        sLp.rightMargin = dp(8);
        mediaSearchRow.addView(mediaSearchInput, sLp);
        Button goBtn = waButton("Search", true, () -> loadGiphyMedia(activePickerMode, value(mediaSearchInput)));
        mediaSearchRow.addView(goBtn);
        drawer.addView(mediaSearchRow);

        ScrollView pickerScroll = new ScrollView(this);
        pickerBody = column();
        pickerBody.setBackgroundColor(cCard());
        pickerBody.setPadding(dp(8), dp(6), dp(8), dp(8));
        pickerScroll.addView(pickerBody);
        drawer.addView(pickerScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        return drawer;
    }

    private void togglePicker(String mode) {
        if (pickerDrawer == null) return;
        hideKeyboard();
        if (pickerDrawer.getVisibility() == View.VISIBLE && mode.equals(activePickerMode)) {
            pickerDrawer.setVisibility(View.GONE);
            return;
        }
        pickerDrawer.setVisibility(View.VISIBLE);
        switchPickerMode(mode);
    }

    private void switchPickerMode(String mode) {
        activePickerMode = mode;
        if ("emoji".equals(mode)) {
            mediaSearchRow.setVisibility(View.GONE);
            renderEmojiGrid();
        } else {
            mediaSearchRow.setVisibility(View.VISIBLE);
            mediaSearchInput.setHint("sticker".equals(mode) ? "Search stickers…" : "Search GIFs…");
            loadGiphyMedia(mode, value(mediaSearchInput));
        }
    }

    private void renderEmojiGrid() {
        pickerBody.removeAllViews();
        // Category bar
        LinearLayout catRow = row();
        catRow.setPadding(0, 0, 0, dp(6));
        for (int i = 0; i < EMOJI_CATS.length; i++) {
            final int idx = i;
            TextView chip = label(EMOJI_CATS[i][0], 12, i == activeEmojiCat ? WHITE : cAccent(), true);
            chip.setBackground(shape(i == activeEmojiCat ? PRIMARY_BUTTON : cCard(), 10));
            chip.setPadding(dp(8), dp(4), dp(8), dp(4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(5);
            chip.setOnClickListener(v -> { activeEmojiCat = idx; renderEmojiGrid(); });
            catRow.addView(chip, lp);
        }
        android.widget.HorizontalScrollView hScroll = new android.widget.HorizontalScrollView(this);
        hScroll.setHorizontalScrollBarEnabled(false);
        hScroll.addView(catRow);
        pickerBody.addView(hScroll);

        // Parse grapheme clusters safely (supports surrogate pairs & variation selectors / ZWJ)
        String raw = EMOJI_CATS[activeEmojiCat][1];
        java.text.BreakIterator it = java.text.BreakIterator.getCharacterInstance();
        it.setText(raw);
        java.util.List<String> list = new java.util.ArrayList<>();
        int start = it.first();
        for (int end = it.next(); end != java.text.BreakIterator.DONE; start = end, end = it.next()) {
            list.add(raw.substring(start, end));
        }

        int cols = 7;
        LinearLayout currentRow = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % cols == 0) {
                currentRow = row();
                pickerBody.addView(currentRow);
            }
            final String emoji = list.get(i);
            TextView cell = new TextView(this);
            cell.setText(emoji);
            cell.setTextSize(24);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, dp(6), 0, dp(6));
            cell.setOnClickListener(v -> { if (composer != null) composer.append(emoji); });
            currentRow.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    private void loadGiphyMedia(String mode, String query) {
        pickerBody.removeAllViews();
        pickerBody.addView(label("Loading " + ("sticker".equals(mode) ? "stickers…" : "GIFs…"), 14, cMuted()));
        requests.execute(() -> {
            HttpsURLConnection conn = null;
            try {
                if (cachedGiphyKey.isEmpty()) {
                    JSONObject media = api.request("GET", "media", null);
                    cachedGiphyKey = media.optString("apiKey", "");
                }
                if (cachedGiphyKey.isEmpty()) throw new Exception("GIPHY is not configured on the server.");
                String type = "sticker".equals(mode) ? "stickers" : "gifs";
                String endpoint = query.isEmpty() ? "trending" : "search";
                String url = "https://api.giphy.com/v1/" + type + "/" + endpoint
                    + "?api_key=" + URLEncoder.encode(cachedGiphyKey, "UTF-8")
                    + "&limit=18&rating=pg-13"
                    + (query.isEmpty() ? "" : "&q=" + URLEncoder.encode(query, "UTF-8"));
                conn = (HttpsURLConnection) URI.create(url).toURL().openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                if (conn.getResponseCode() != 200) throw new Exception("GIPHY request failed.");
                var out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                try (InputStream in = conn.getInputStream()) {
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                }
                JSONObject payload = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
                JSONArray items = payload.optJSONArray("data");
                main.post(() -> {
                    if (!destroyed && roomId != null && mode.equals(activePickerMode)) renderGiphyGrid(items);
                });
            } catch (Exception err) {
                main.post(() -> {
                    if (destroyed || pickerBody == null) return;
                    pickerBody.removeAllViews();
                    pickerBody.addView(label(err.getMessage(), 14, cDanger()));
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private void renderGiphyGrid(JSONArray items) {
        pickerBody.removeAllViews();
        if (items == null || items.length() == 0) {
            pickerBody.addView(label("No results found.", 14, cMuted()));
            return;
        }
        int cols = 3;
        LinearLayout gridRow = null;
        int added = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject obj = items.optJSONObject(i);
            if (obj == null) continue;
            JSONObject images = obj.optJSONObject("images");
            if (images == null) continue;
            String preview = images.optJSONObject("fixed_width_small") != null
                ? images.optJSONObject("fixed_width_small").optString("url") : "";
            String full = images.optJSONObject("fixed_height") != null
                ? images.optJSONObject("fixed_height").optString("url") : preview;
            if (preview.isEmpty() || full.isEmpty()) continue;

            if (added % cols == 0) {
                gridRow = row();
                pickerBody.addView(gridRow);
            }
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackgroundColor(cEvent());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(96), 1);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            iv.setOnClickListener(v -> sendMedia(full));
            gridRow.addView(iv, lp);
            MediaLoader.load(iv, preview);
            added++;
        }
    }

    private void sendMedia(String gifUrl) {
        if (roomId == null) return;
        String code = roomId;
        String key = roomAdminKey;
        if (pickerDrawer != null) pickerDrawer.setVisibility(View.GONE);
        run(() -> api.request("POST", "rooms/" + code + "/messages", json("kind", "gif", "gifUrl", gifUrl, "text", ""), key),
            res -> { rendered = ""; refreshChat(); }, this::showErrorToast);
    }

    private void scheduleRefresh() {
        main.removeCallbacks(refresh);
        if (visible && roomId != null) main.post(refresh);
    }

    private void refreshChat() {
        if (refreshing || roomId == null) return;
        refreshing = true;
        String code = roomId;
        String key = roomAdminKey;
        int version = viewVersion;
        long mutation = messageMutationVersion;
        requests.execute(() -> {
            try {
                JSONObject data = api.request("GET", "rooms/" + code, null, key);
                main.post(() -> {
                    refreshing = false;
                    if (!destroyed && viewVersion == version && roomId != null) {
                        if (mutation != messageMutationVersion) refreshChat();
                        else displayThread(data);
                    }
                });
            } catch (Exception error) {
                main.post(() -> {
                    refreshing = false;
                    if (destroyed || viewVersion != version || roomId == null) return;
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
        if (settingsActionBtn != null) {
            settingsActionBtn.setVisibility("admin".equals(myRole) ? View.VISIBLE : View.GONE);
        }
        if (topUsernameBtn != null) {
            topUsernameBtn.setText(myDisplayName + " ↻");
        }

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
        sendButton.setEnabled(!amMuted && !sending);

        long expiresAt = room.optLong("expiresAt");
        String exp = expiresAt > 0 ? formatExpiryShort(expiresAt) : "";
        roomSubtitle.setText(onlineCount + "/" + totalMembers + " online"
            + ("admin".equals(myRole) ? " · ADMIN" : "") + (exp.isEmpty() ? "" : " · " + exp));

        JSONArray entries = data.optJSONArray("messages");
        if(visible&&roomId.equals(HuskyPush.visibleRoom)&&entries!=null){
            long latestId=0;
            for(int i=0;i<entries.length();i++){JSONObject entry=entries.optJSONObject(i);if(entry!=null&&!"event".equals(entry.optString("kind")))latestId=Math.max(latestId,entry.optLong("id"));}
            markRoomRead(roomId,latestId);
        }
        String snapshot = entries == null ? "[]" : entries.toString();
        if (snapshot.equals(rendered)) return;
        boolean wasEmpty = rendered.isEmpty();
        rendered = snapshot;
        if (entries != null) {
            boolean incoming = false;
            for (int i = 0; i < entries.length(); i++) {
                JSONObject message = entries.optJSONObject(i);
                if (message == null || "event".equals(message.optString("kind"))) continue;
                long id = message.optLong("id");
                if (id <= 0 || !notificationMessageIds.add(id)) continue;
                if (!notificationBaselineReady || message.optBoolean("isMine")) continue;
                boolean mentioned=RoomRules.mentioned(message.optString("text"),myDisplayName);
                if(blockedSenders().contains(message.optString("senderId")))continue;
                boolean alert=RoomState.alert(this,roomId,mentioned);
                incoming |= alert;
                if (!visible && !HuskyPush.registered(this, roomId)) {
                    String body = message.optString("displayName", "Member") + ": "
                        + ("gif".equals(message.optString("kind"))
                            ? "Sent a GIF/Sticker" : message.optString("text", ""));
                    RoomState.receive(this,roomId,id,message.optLong("createdAt"),body,room.optBoolean("hasPassword"));
                    if(alert)HuskyNotifications.postSystemNotification(this,room.optString("name","Husky"),body,roomId+":"+id,room.optBoolean("hasPassword"),mentioned);
                }
            }
            notificationBaselineReady = true;
            if (incoming && visible) playNotificationSound();
        }

        Map<Long, JSONObject> byId = new HashMap<>();
        if (entries != null) {
            for (int i = 0; i < entries.length(); i++) {
                JSONObject m = entries.optJSONObject(i);
                if (m != null) byId.put(m.optLong("id"), m);
            }
        }

        boolean nearBottom = messages.getHeight() - thread.getHeight() - thread.getScrollY() < dp(80);
        int scrollPosition = thread.getScrollY();
        Set<String> blocked = blockedSenders();
        Set<Long> wanted = new HashSet<>();
        for (JSONObject message : byId.values()) {
            if ("event".equals(message.optString("kind")) || message.optBoolean("isMine")
                || !blocked.contains(message.optString("senderId"))) wanted.add(message.optLong("id"));
        }
        for (Long oldId : new HashSet<>(messageViews.keySet())) {
            if (!wanted.contains(oldId)) {
                messages.removeView(messageViews.remove(oldId));
                messageViewKeys.remove(oldId);
            }
        }
        if (messageViews.isEmpty()) messages.removeAllViews();
        int messageIndex = 0;

        if (entries == null || entries.length() == 0) {
            TextView empty = label("No messages yet. Say hello!", 13, cMuted());
            empty.setBackground(shape(cEvent(), 12));
            empty.setPadding(dp(12), dp(6), dp(12), dp(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            messages.addView(empty, lp);
        } else {
            int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
            for (int i = 0; i < entries.length(); i++) {
                JSONObject message = entries.optJSONObject(i);
                if (message == null) continue;
                String kind = message.optString("kind", "text");
                if (!wanted.contains(message.optLong("id"))) continue;
                long messageId = message.optLong("id");
                JSONObject quoted = byId.get(message.optLong("replyToId"));
                String viewKey = message.toString() + (quoted == null ? "" : quoted.toString());
                View existing = messageViews.get(messageId);
                if (existing != null && viewKey.equals(messageViewKeys.get(messageId))) {
                    placeMessageView(existing, messageIndex++);
                    continue;
                }
                if ("event".equals(kind)) {
                    TextView event = label(message.optString("text"), 12, cMuted());
                    event.setBackground(shape(cEvent(), 10));
                    event.setPadding(dp(10), dp(4), dp(10), dp(4));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                    lp.gravity = Gravity.CENTER_HORIZONTAL;
                    lp.setMargins(0, dp(4), 0, dp(4));
                    event.setLayoutParams(lp);
                    rememberMessageView(messageId, viewKey, event, messageIndex++);
                    continue;
                }
                boolean mine = message.optBoolean("isMine");
                if (!mine && blocked.contains(message.optString("senderId"))) continue;

                LinearLayout bubble = column();
                bubble.setBackground(shape(mine ? cOutgoing() : cCard(), 14));
                bubble.setElevation(dp(1));
                bubble.setPadding(dp(11), dp(7), dp(11), dp(6));
                bubble.setLayoutParams(bubbleLayout(mine));

                if (!mine) {
                    String senderLabel = message.optString("displayName", "Member")
                        + ("admin".equals(message.optString("role")) ? " · ADMIN" : "");
                    int nameColor = cAccent();
                    bubble.addView(label(senderLabel, 12, nameColor, true));
                }

                long rId = message.optLong("replyToId");
                if (rId > 0 && byId.containsKey(rId)) {
                    JSONObject parent = byId.get(rId);
                    LinearLayout quote = column();
                    quote.setBackground(shape(0x14000000, 8));
                    quote.setPadding(dp(8), dp(4), dp(8), dp(4));
                    quote.addView(label(parent.optString("displayName", "Member"), 11, cAccent(), true));
                    String parentText = "gif".equals(parent.optString("kind")) ? "GIF / Sticker" : parent.optString("text", "");
                    quote.addView(label(parentText, 12, cMuted()));
                    bubble.addView(quote);
                    bubble.addView(space(3));
                }

                if ("gif".equals(kind)) {
                    String gifUrl = message.optString("gifUrl", "");
                    if (gifUrl.startsWith("https://")) {
                        ImageView img = new ImageView(this);
                        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        img.setAdjustViewBounds(true);
                        LinearLayout.LayoutParams imgLp = new LinearLayout.LayoutParams(dp(190), dp(140));
                        bubble.addView(img, imgLp);
                        MediaLoader.load(img, gifUrl);
                    }
                    String caption = message.optString("text", "");
                    if (!caption.isEmpty()) bubble.addView(label(caption, 14, cInk()));
                } else {
                    TextView msgTv = label(message.optString("text"), 15, cInk());
                    Linkify.addLinks(msgTv, Linkify.WEB_URLS);
                    msgTv.setLinkTextColor(cLink());
                    msgTv.setMovementMethod(LinkMovementMethod.getInstance());
                    bubble.addView(msgTv);
                }

                JSONArray reactions = message.optJSONArray("reactions");
                if (reactions != null && reactions.length() > 0) {
                    LinearLayout reactRow = row();
                    for (int r = 0; r < reactions.length(); r++) {
                        JSONObject rx = reactions.optJSONObject(r);
                        if (rx == null || rx.optInt("count") <= 0) continue;
                        String emoji = rx.optString("emoji");
                        TextView chip = label(emoji + " " + rx.optInt("count"), 11, cInk());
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
                    TextView time = label(stamp, 13, cMuted());
                    time.setGravity(Gravity.END);
                    bubble.addView(time);
                }

                attachWhatsAppSwipeAndHold(bubble, message, touchSlop);
                rememberMessageView(messageId, viewKey, bubble, messageIndex++);
            }
        }
        if (pendingSendView != null) placeMessageView(pendingSendView, messages.getChildCount());
        thread.post(() -> {
            if (nearBottom) thread.fullScroll(View.FOCUS_DOWN);
            else thread.scrollTo(0, scrollPosition);
        });
    }

    private void placeMessageView(View view, int index) {
        if (view.getParent() == messages && messages.indexOfChild(view) == index) return;
        if (view.getParent() == messages) messages.removeView(view);
        messages.addView(view, Math.min(index, messages.getChildCount()));
    }

    private void rememberMessageView(long id, String key, View view, int index) {
        View old = messageViews.put(id, view);
        if (old != null) messages.removeView(old);
        messageViewKeys.put(id, key);
        placeMessageView(view, index);
    }

    private void attachWhatsAppSwipeAndHold(View bubble, JSONObject message, int touchSlop) {
        bubble.setOnClickListener(v -> showQuickReactionBar(message));
        bubble.setOnLongClickListener(v -> { showMessageActions(message); return true; });
        bubble.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            boolean swiping, buzzed;

            @Override public boolean onTouch(View v, MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN -> {
                        downX = ev.getRawX();
                        downY = ev.getRawY();
                        swiping = false;
                        buzzed = false;
                    }
                    case MotionEvent.ACTION_MOVE -> {
                        float dx = ev.getRawX() - downX;
                        float dy = ev.getRawY() - downY;
                        if (!swiping && dx > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                            swiping = true;
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        if (swiping) {
                            float tx = Math.max(0f, Math.min(dp(64), dx));
                            v.setTranslationX(tx);
                            if (!buzzed && tx >= dp(40)) {
                                buzzed = true;
                                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                            }
                            return true;
                        }
                    }
                    case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (swiping) {
                            boolean trigger = v.getTranslationX() >= dp(40);
                            v.animate().translationX(0f).setDuration(140).start();
                            v.getParent().requestDisallowInterceptTouchEvent(false);
                            if (trigger && ev.getActionMasked() == MotionEvent.ACTION_UP) {
                                startReply(message);
                            }
                            return true;
                        }
                    }
                }
                return false;
            }
        });
    }

    private void startReply(JSONObject message) {
        replyToId = message.optLong("id");
        String preview = "gif".equals(message.optString("kind")) ? "GIF / Sticker" : message.optString("text", "");
        replyBannerText.setText("Replying to " + message.optString("displayName", "Member") + ": " + preview);
        replyBanner.setVisibility(View.VISIBLE);
        if (composer != null) {
            composer.requestFocus();
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null) imm.showSoftInput(composer, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void showQuickReactionBar(JSONObject message) {
        long msgId = message.optLong("id");
        LinearLayout reactBar = row();
        reactBar.setGravity(Gravity.CENTER_HORIZONTAL);
        reactBar.setPadding(dp(12), dp(14), dp(12), dp(14));
        AlertDialog dialog = new AlertDialog.Builder(this).setView(reactBar).create();
        for (String emoji : REACTIONS) {
            TextView btn = new TextView(this);
            btn.setText(emoji);
            btn.setTextSize(26);
            btn.setPadding(dp(8), dp(6), dp(8), dp(6));
            btn.setOnClickListener(v -> {
                dialog.dismiss();
                toggleReaction(msgId, emoji);
            });
            reactBar.addView(btn);
        }
        dialog.show();
    }

    private void showMessageActions(JSONObject message) {
        long msgId = message.optLong("id");
        boolean mine = message.optBoolean("isMine");
        String sender = message.optString("senderId");
        boolean isAdmin = "admin".equals(myRole);

        LinearLayout sheet = column();
        sheet.setPadding(dp(16), dp(10), dp(16), dp(8));

        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Message options").setView(sheet)
            .setNegativeButton("Close", null).create();

        if (mine && "text".equals(message.optString("kind", "text"))) {
            sheet.addView(waButton("Edit message", true, () -> {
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
        if (sheet.getChildCount() == 0) {
            sheet.addView(label("No actions available for this message.", 14, cMuted()));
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
        if (replyBanner != null) replyBanner.setVisibility(View.GONE);
    }

    private static final String[] WORD_ADJ = {
        "Amber", "Brisk", "Calm", "Clever", "Cosmic", "Daring", "Gentle", "Golden", "Happy", "Jolly",
        "Lucky", "Mellow", "Misty", "Quiet", "Silver", "Sunny", "Swift", "Velvet", "Wild", "Witty"
    };
    private static final String[] WORD_NOUN = {
        "Badger", "Comet", "Dolphin", "Falcon", "Fox", "Gecko", "Heron", "Husky", "Koala", "Lynx",
        "Marten", "Otter", "Panda", "Puffin", "Raven", "Robin", "Tiger", "Wombat", "Finch", "Hawk"
    };

    private void regenerateUsername() {
        if (roomId == null || busy) return;
        SecureRandom rng = new SecureRandom();
        String sep = new String[] {" ", "_", "-"}[rng.nextInt(3)];
        String next = WORD_ADJ[rng.nextInt(WORD_ADJ.length)] + sep + WORD_NOUN[rng.nextInt(WORD_NOUN.length)];
        if (next.length() > 24) next = next.substring(0, 24);
        final String candidate = next;
        runSilent(() -> api.request("PATCH", "rooms/" + roomId + "/username", json("displayName", candidate), roomAdminKey),
            res -> {
                myDisplayName = res.optString("displayName", candidate);
                if (topUsernameBtn != null) topUsernameBtn.setText(myDisplayName + " ↻");
                toast("Username: " + myDisplayName);
                rendered = "";
                refreshChat();
            }, this::showErrorToast);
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
            info.addView(label(line, 15, cInk(), true));
            info.addView(label(online ? "● online" : "away", 12, online ? cAccent() : cMuted()));
            rowView.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

            if (isAdmin && !mName.equals(myDisplayName)) {
                TextView mod = label("Manage", 13, cAccent(), true);
                mod.setBackground(shape(cCard(), 8));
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
            + "\nYour role: " + ("admin".equals(myRole) ? "ADMIN" : "GUEST")
            + "\nAccess: " + (room != null && room.optBoolean("hasPassword") ? "Password protected" : "Open room")
            + (desc.isEmpty() ? "" : "\n\nDescription:\n" + desc)
            + (rules.isEmpty() ? "" : "\n\nRules:\n" + rules);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton("Copy code", (d, w) -> copyText("Room code", roomId))
            .setNegativeButton("Close", null);
        if ("admin".equals(myRole)) {
            b.setNeutralButton("Room settings", (d, w) -> showRoomSettingsDialog());
        }
        b.show();
    }

    private void showRoomSettingsDialog() {
        JSONObject room = currentThread != null ? currentThread.optJSONObject("room") : null;
        LinearLayout form = column();
        form.setPadding(dp(16), dp(8), dp(16), dp(8));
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

        if (currentThread != null) {
            JSONArray activity = currentThread.optJSONArray("activity");
            if (activity != null && activity.length() > 0) {
                form.addView(space(10));
                form.addView(label("Recent admin activity", 13, cAccent(), true));
                int max = Math.min(8, activity.length());
                for (int i = activity.length() - 1; i >= activity.length() - max; i--) {
                    JSONObject item = activity.optJSONObject(i);
                    if (item != null) form.addView(label("• " + item.optString("text"), 12, cMuted()));
                }
            }
        }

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
            HuskyPush.forgetRoom(this,leavingId);
            requests.execute(() -> {
                try { api.request("POST", "rooms/" + leavingId + "/leave", json(), key); HuskyPush.sync(this,api); } catch (Exception ignored) {}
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
        if (sending || roomId == null) return;
        String text = value(composer);
        if (text.isEmpty()) return;
        String code = roomId, key = roomAdminKey;
        int version = viewVersion;
        long rId = replyToId;
        EditText activeComposer = composer;
        sending = true;
        sendButton.setEnabled(false);
        LinearLayout pending = column();
        pending.setBackground(shape(cOutgoing(), 14));
        pending.setPadding(dp(11), dp(7), dp(11), dp(6));
        pending.setLayoutParams(bubbleLayout(true));
        pending.addView(label(text, 15, cInk()));
        pending.addView(label("Sending…", 13, cMuted()));
        pendingSendView = pending;
        messages.addView(pending);
        thread.post(() -> thread.fullScroll(View.FOCUS_DOWN));
        JSONObject body = rId > 0
            ? json("text", text, "kind", "text", "replyToId", rId)
            : json("text", text, "kind", "text");
        requests.execute(() -> {
            try {
                JSONObject response = api.request("POST", "rooms/" + code + "/messages", body, key);
                main.post(() -> {
                    if (destroyed || version != viewVersion || !code.equals(roomId)) return;
                    sending = false;
                    if (pendingSendView != null) messages.removeView(pendingSendView);
                    pendingSendView = null;
                    if (value(activeComposer).equals(text)) activeComposer.setText("");
                    clearReply();
                    sendButton.setEnabled(true);
                    messageMutationVersion++;
                    JSONObject confirmed = response.optJSONObject("message");
                    if (confirmed != null && currentThread != null) {
                        JSONArray items = currentThread.optJSONArray("messages");
                        boolean present = false;
                        if (items != null) {
                            for (int i = 0; i < items.length(); i++)
                                if (items.optJSONObject(i) != null && items.optJSONObject(i).optLong("id") == confirmed.optLong("id")) present = true;
                            if (!present) items.put(confirmed);
                            displayThread(currentThread);
                        } else refreshChat();
                    } else refreshChat();
                });
            } catch (Exception error) {
                main.post(() -> {
                    if (destroyed || version != viewVersion || !code.equals(roomId)) return;
                    sending = false;
                    if (pendingSendView != null) messages.removeView(pendingSendView);
                    pendingSendView = null;
                    sendButton.setEnabled(true);
                    showErrorToast(error);
                });
            }
        });
    }

    private void showSettings() {
        simpleScreen("Settings", signedInAccount ? "@" + username + " · Permanent username" : "Guest mode");
        showingAccountForm = true;

        // Profile summary header (WhatsApp-style)
        LinearLayout profileRow = row();
        profileRow.setPadding(dp(4), dp(4), dp(4), dp(14));
        TextView avatar = new TextView(this);
        String initial = !userAvatar.isEmpty() ? userAvatar
            : (signedInAccount && !username.isEmpty() ? username.substring(0, 1).toUpperCase(Locale.ROOT)
            : ACCOUNT_AVATARS[Math.abs(accountKey().hashCode()) % ACCOUNT_AVATARS.length]);
        avatar.setText(initial);
        avatar.setTextSize(22);
        avatar.setTypeface(Typeface.DEFAULT_BOLD);
        avatar.setTextColor(WHITE);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(shape(AVATAR_COLORS[Math.abs(accountKey().hashCode()) % AVATAR_COLORS.length], 26));
        avatar.setOnClickListener(v -> showAvatarPicker());
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(52), dp(52));
        avLp.rightMargin = dp(14);
        profileRow.addView(avatar, avLp);
        LinearLayout pInfo = column();
        pInfo.addView(label(signedInAccount ? "@" + username : "Guest", 18, cInk(), true));
        pInfo.addView(label("Tap logo to change · " + (signedInAccount ? "Signed in" : "Guest mode"), 13, cMuted()));
        profileRow.addView(pInfo, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(profileRow);

        View divTop = new View(this);
        divTop.setBackgroundColor(cDivider());
        root.addView(divTop, new LinearLayout.LayoutParams(-1, dp(1)));

        root.addView(settingsRow("👤", "Account",
            signedInAccount ? "Signed in as @" + username + " · Tap to manage" : "Sign in or create an account",
            this::showAccountQuickDialog));

        String lockSub = isAppLockEnabled()
            ? (isBiometricEnabled() ? "4-digit PIN + Fingerprint enabled" : "4-digit PIN enabled (phone only)")
            : "Set a 4-digit PIN or Fingerprint lock";
        root.addView(settingsRow("🔒", "App Lock & Privacy", lockSub, this::showAppLockAndPrivacyDialog));

        String themeMode = getPreferences(MODE_PRIVATE).getString("theme_mode", "dark");
        String themeLabel = "light".equals(themeMode) ? "Light" : ("system".equals(themeMode) ? "Follow system" : "Dark");
        root.addView(settingsRow("🎨", "Theme",
            "Current: " + themeLabel + " (Dark, Light, System)",
            this::showThemeDialog));

        boolean notifOn = getPreferences(MODE_PRIVATE).getBoolean("notif_enabled", true);
        root.addView(settingsRow("🔔", "Notifications",
            (notifOn ? "Message alerts on" : "Message alerts muted") + " · Tap to change sound",
            this::showNotificationsDialog));

        root.addView(settingsRow("🔄", "Updates",
            "Current v" + BuildConfig.VERSION_NAME + " · Check GitHub releases",
            () -> checkForUpdates(false)));

        root.addView(settingsRow("🌐", "Open in browser",
            "Launch Husky web chat in your browser",
            () -> openInBrowser(api.host() + "/")));

        root.addView(settingsRow("ℹ️", "About Husky",
            "Version " + BuildConfig.VERSION_NAME + " · Temporary private chats",
            () -> new AlertDialog.Builder(this).setTitle("Husky")
                .setMessage("Version " + BuildConfig.VERSION_NAME + "\nTemporary, private group chats.")
                .setPositiveButton("Close", null).show()));

        root.addView(space(14));
        root.addView(waButton("Back to chats", true, () -> { if (!busy) showRooms(); }));
    }

    private LinearLayout settingsRow(String icon, String title, String subtitle, Runnable onClick) {
        LinearLayout item = row();
        item.setPadding(dp(4), dp(14), dp(4), dp(14));
        TextView ic = label(icon, 20, cMuted());
        ic.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(40), -2);
        icLp.rightMargin = dp(10);
        item.addView(ic, icLp);
        LinearLayout textCol = column();
        textCol.addView(label(title, 16, cInk(), true));
        textCol.addView(label(subtitle, 13, cMuted()));
        item.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1));
        item.setOnClickListener(v -> onClick.run());
        return item;
    }

    private void showAvatarPicker() {
        new AlertDialog.Builder(this)
            .setTitle("Choose Husky logo")
            .setItems(ACCOUNT_AVATARS, (d, idx) -> {
                String chosen = ACCOUNT_AVATARS[idx];
                userAvatar = chosen;
                if (signedInAccount) {
                    runSilent(() -> api.request("POST", "account/profile", json("avatar", chosen)),
                        res -> { toast("Logo updated."); showSettings(); }, this::showErrorToast);
                } else {
                    toast("Logo updated.");
                    showSettings();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void showAccountQuickDialog() {
        if (signedInAccount) {
            new AlertDialog.Builder(this)
                .setTitle("Account")
                .setMessage("Signed in as @" + username + "\nYour username is kept across devices.")
                .setNegativeButton("Close", null)
                .setPositiveButton("Sign out", (d, w) -> signOut())
                .show();
        } else {
            new AlertDialog.Builder(this)
                .setTitle("Account")
                .setMessage("Sign in to keep your username across devices, or create a new account.")
                .setNeutralButton("Cancel", null)
                .setNegativeButton("Sign up", (d, w) -> showAuth(true))
                .setPositiveButton("Sign in", (d, w) -> showAuth(false))
                .show();
        }
    }

    private void showThemeDialog() {
        String current = getPreferences(MODE_PRIVATE).getString("theme_mode", "dark");
        int checked = "light".equals(current) ? 1 : ("system".equals(current) ? 2 : 0);
        String[] options = {"Dark (WhatsApp)", "Light", "Follow system"};
        String[] values = {"dark", "light", "system"};
        new AlertDialog.Builder(this)
            .setTitle("App theme")
            .setSingleChoiceItems(options, checked, (d, which) -> {
                getPreferences(MODE_PRIVATE).edit().putString("theme_mode", values[which]).apply();
                d.dismiss();
                toast("Theme set to " + options[which]);
                showSettings();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void ensureNotificationPermission(boolean force) {
        if (Build.VERSION.SDK_INT < 33) return;
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        if (!force && getPreferences(MODE_PRIVATE).getBoolean("notif_perm_asked", false)) return;
        getPreferences(MODE_PRIVATE).edit().putBoolean("notif_perm_asked", true).apply();
        requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 902);
    }

    private void showNotificationsDialog() {
        ensureNotificationPermission(true);
        LinearLayout box = column();
        box.setPadding(dp(18), dp(10), dp(18), dp(6));
        CheckBox notifToggle = new CheckBox(this);
        notifToggle.setText("Message notification alerts");
        notifToggle.setTextColor(cInk());
        notifToggle.setChecked(getPreferences(MODE_PRIVATE).getBoolean("notif_enabled", true));
        notifToggle.setOnCheckedChangeListener((btn, checked) -> {
            getPreferences(MODE_PRIVATE).edit().putBoolean("notif_enabled", checked).apply();
            HuskyPush.sync(this,api);
            toast(checked ? "Message notifications enabled." : "Message notifications muted.");
        });
        box.addView(notifToggle);
        CheckBox previews=new CheckBox(this);
        previews.setText("Show message previews");previews.setTextColor(cInk());
        previews.setChecked(getPreferences(MODE_PRIVATE).getBoolean("notif_preview",true));
        previews.setOnCheckedChangeListener((button,on)->{
            getPreferences(MODE_PRIVATE).edit().putBoolean("notif_preview",on).apply();
            NotificationManager manager=getSystemService(NotificationManager.class);if(manager!=null)manager.cancelAll();
        });
        box.addView(previews);
        box.addView(label("Locked rooms always hide message text. Long-press a room for mute and mention settings.",13,cMuted()));
        box.addView(space(8));
        box.addView(waButton("Select notification sound", false, this::pickNotificationSound));
        box.addView(waButton("Android notification settings", false, this::openNotificationSettings));
        box.addView(waButton("Send test notification", true, () -> {
            NotificationManager manager = getSystemService(NotificationManager.class);
            String channel = ensureMessageChannel();
            if (manager == null || !manager.areNotificationsEnabled()
                || manager.getNotificationChannel(channel).getImportance() == NotificationManager.IMPORTANCE_NONE) {
                toast("Notifications are blocked. Enable them in Android notification settings.");
                openNotificationSettings();
                return;
            }
            if (!getPreferences(MODE_PRIVATE).getBoolean("notif_enabled", true)) {
                toast("Enable message notification alerts first.");
                return;
            }
            postSystemNotification("Husky notification test", "Message previews and the selected sound are ready to test.");
            toast("Test sent. Check your notification shade.");
        }));
        new AlertDialog.Builder(this)
            .setTitle("Notifications")
            .setView(box)
            .setPositiveButton("Done", (d, w) -> showSettings())
            .show();
    }

    private void showAppLockAndPrivacyDialog() {
        LinearLayout box = column();
        box.setPadding(dp(18), dp(10), dp(18), dp(6));
        boolean enabled = isAppLockEnabled();
        box.addView(waButton(enabled ? "Change 4-digit PIN" : "Enable 4-digit PIN lock", true, this::showAppLockSetupDialog));
        if (enabled) {
            box.addView(space(8));
            CheckBox bioToggle = new CheckBox(this);
            bioToggle.setText("Unlock with Fingerprint / Biometrics");
            bioToggle.setTextColor(cInk());
            bioToggle.setChecked(isBiometricEnabled());
            bioToggle.setOnCheckedChangeListener((btn, checked) -> {
                getPreferences(MODE_PRIVATE).edit().putBoolean("applock_biometric", checked).apply();
                toast(checked ? "Fingerprint unlock enabled." : "Fingerprint unlock disabled.");
            });
            box.addView(bioToggle);
            box.addView(space(8));
            box.addView(waButton("Disable App Lock", false, () -> {
                getPreferences(MODE_PRIVATE).edit()
                    .remove("applock_pin_hash").remove("applock_pin_salt").remove("applock_biometric").apply();
                toast("App Lock disabled.");
                showSettings();
            }));
        }
        box.addView(space(8));
        box.addView(waButton("Privacy & safety policies", false, this::showPolicyMenu));
        new AlertDialog.Builder(this)
            .setTitle("App Lock & Privacy")
            .setView(box)
            .setNegativeButton("Close", null)
            .show();
    }

    private void showAppLockSetupDialog() {
        LinearLayout box = column();
        box.setPadding(dp(18), dp(8), dp(18), dp(4));
        box.addView(label("Enter a 4-digit PIN (stored only on this phone)", 13, cMuted()));
        EditText[] boxes1 = createPinBoxes(box);
        box.addView(space(10));
        box.addView(label("Confirm 4-digit PIN", 13, cMuted()));
        EditText[] boxes2 = createPinBoxes(box);
        new AlertDialog.Builder(this)
            .setTitle("Set 4-digit App Lock PIN")
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save PIN", (d, w) -> {
                String p1 = readPinBoxes(boxes1);
                String p2 = readPinBoxes(boxes2);
                if (p1.length() != 4 || !p1.equals(p2)) {
                    toast("Enter matching 4-digit PINs.");
                    return;
                }
                byte[] saltBytes = new byte[16];
                new SecureRandom().nextBytes(saltBytes);
                String salt = bytesToHex(saltBytes);
                String hash = sha256Hex(salt + ":" + p1);
                getPreferences(MODE_PRIVATE).edit()
                    .putString("applock_pin_salt", salt)
                    .putString("applock_pin_hash", hash)
                    .apply();
                toast("4-digit App Lock enabled.");
                showSettings();
            })
            .show();
    }

    private EditText[] createPinBoxes(LinearLayout parent) {
        LinearLayout row = row();
        row.setGravity(Gravity.CENTER_HORIZONTAL);
        row.setPadding(0, dp(6), 0, dp(4));
        EditText[] boxes = new EditText[4];
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            EditText et = new EditText(this);
            et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            et.setFilters(new InputFilter[] {new InputFilter.LengthFilter(1)});
            et.setGravity(Gravity.CENTER);
            et.setTextSize(20);
            et.setTypeface(Typeface.DEFAULT_BOLD);
            et.setTextColor(WHITE);
            et.setBackground(shape(WA_TEAL_DARK, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(48), dp(54));
            lp.setMargins(dp(5), 0, dp(5), 0);
            et.setLayoutParams(lp);
            boxes[i] = et;
            row.addView(et);
        }
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            boxes[i].addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (s != null && s.length() == 1 && idx < 3) boxes[idx + 1].requestFocus();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
        parent.addView(row);
        return boxes;
    }

    private static String readPinBoxes(EditText[] boxes) {
        StringBuilder sb = new StringBuilder(4);
        for (EditText b : boxes) sb.append(b.getText().toString().trim());
        return sb.toString();
    }

    private boolean isAppLockEnabled() {
        return !getPreferences(MODE_PRIVATE).getString("applock_pin_hash", "").isEmpty();
    }

    private boolean isBiometricEnabled() {
        return getPreferences(MODE_PRIVATE).getBoolean("applock_biometric", false);
    }

    private void showAppLockScreen(Runnable onUnlocked) {
        simpleScreen("Husky Locked", "Enter your 4-digit PIN");
        LinearLayout card = column();
        card.setBackground(shape(cCard(), 16));
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.addView(label("🔒  App Lock", 18, cInk(), true));
        card.addView(label("PIN is stored only on this phone.", 13, cMuted()));
        EditText[] pinBoxes = createPinBoxes(card);

        Runnable tryPin = () -> {
            var prefs = getPreferences(MODE_PRIVATE);
            String salt = prefs.getString("applock_pin_salt", "");
            String expected = prefs.getString("applock_pin_hash", "");
            String actual = sha256Hex(salt + ":" + readPinBoxes(pinBoxes));
            if (!expected.isEmpty() && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) {
                onUnlocked.run();
            } else {
                status.setVisibility(View.VISIBLE);
                status.setText("Incorrect PIN.");
                for (EditText b : pinBoxes) b.setText("");
                pinBoxes[0].requestFocus();
            }
        };

        pinBoxes[3].addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s != null && s.length() == 1 && readPinBoxes(pinBoxes).length() == 4) tryPin.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        card.addView(space(12));
        card.addView(waButton("Unlock", true, tryPin));
        if (isBiometricEnabled()) {
            card.addView(space(8));
            card.addView(waButton("Use Fingerprint", false, () -> triggerBiometricUnlock(onUnlocked)));
            main.post(() -> triggerBiometricUnlock(onUnlocked));
        }
        root.addView(card);
        pinBoxes[0].requestFocus();
    }

    private void triggerBiometricUnlock(Runnable onUnlocked) {
        try {
            BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                .setTitle("Unlock Husky")
                .setSubtitle("Use your fingerprint to unlock")
                .setNegativeButton("Use PIN", getMainExecutor(), (d, w) -> {})
                .build();
            prompt.authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    main.post(onUnlocked);
                }
            });
        } catch (Exception ignored) {}
    }

    private String ensureMessageChannel() { return HuskyNotifications.ensureMessageChannel(this); }
    private AudioAttributes notificationAudioAttributes() { return HuskyNotifications.notificationAudioAttributes(); }
    private void openNotificationSettings() {
        String channel = ensureMessageChannel();
        try {
            startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                .putExtra(Settings.EXTRA_CHANNEL_ID, channel));
        } catch (ActivityNotFoundException unavailable) {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }


    private void postSystemNotification(String title, String body) {
        HuskyNotifications.postSystemNotification(this, title, body, roomId==null?"test":roomId+":poll");
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return bytesToHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return "";
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.ROOT, "%02x", b));
        return sb.toString();
    }

    private void openInBrowser(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast("No browser available.");
        }
    }

    private void pickNotificationSound() {
        String saved = getPreferences(MODE_PRIVATE).getString("notif_sound_uri", null);
        Uri current = saved == null
            ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            : (saved.isEmpty() ? null : Uri.parse(saved));
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select notification sound")
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current);
        try {
            startActivityForResult(intent, REQ_RINGTONE);
        } catch (ActivityNotFoundException e) {
            toast("No sound picker available on this device.");
        }
    }

    private void playNotificationSound() {
        if (!getPreferences(MODE_PRIVATE).getBoolean("notif_enabled", true)) return;
        try {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager == null || !manager.areNotificationsEnabled()) return;
            NotificationChannel channel = manager.getNotificationChannel(ensureMessageChannel());
            if (channel == null || channel.getImportance() < NotificationManager.IMPORTANCE_DEFAULT) return;
            Uri uri = channel.getSound();
            if (uri == null) return;
            if (foregroundAlert != null) foregroundAlert.stop();
            foregroundAlert = RingtoneManager.getRingtone(this, uri);
            if (foregroundAlert != null) {
                foregroundAlert.setAudioAttributes(notificationAudioAttributes());
                foregroundAlert.play();
            }
        } catch (Exception error) {
            android.util.Log.w("HuskyNotifications", "Could not play message sound", error);
        }
    }

    private void signOut() {
        run(() -> {
            JSONObject response = api.request("POST", "account/logout", json());
            HuskyPush.clear(this, api);
            api.forgetSession();
            return response;
        }, data -> {
            username = "";
            userAvatar = "";
            signedInAccount = false;
            toast("Signed out.");
            showRooms();
        }, this::showError);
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
        TextView text = label("", 16, cInk());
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
                        var prefs = getPreferences(MODE_PRIVATE);
                        int seenCode = prefs.getInt("update_seen_code", 0);
                        long seenAt = prefs.getLong("update_seen_at", 0L);
                        if (seenCode != finalCode || seenAt <= 0L) {
                            seenAt = System.currentTimeMillis();
                            prefs.edit().putInt("update_seen_code", finalCode).putLong("update_seen_at", seenAt).apply();
                        }
                        long daysElapsed = (System.currentTimeMillis() - seenAt) / 86400000L;
                        boolean force = daysElapsed >= 7;
                        AlertDialog.Builder b = new AlertDialog.Builder(this)
                            .setTitle(force ? "Update required (" + tag + ")" : "Update available (" + tag + ")")
                            .setMessage(force
                                ? "This version of Husky is over 7 days behind. Please update now to continue."
                                : "A newer version of Husky is ready (current v" + BuildConfig.VERSION_NAME + "). Update within " + Math.max(1, 7 - daysElapsed) + " day(s).")
                            .setCancelable(!force)
                            .setPositiveButton("Update now", (d, w) -> downloadAndInstallApk(finalUrl, force));
                        if (!force) b.setNegativeButton("Later", null);
                        b.show();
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

    private void downloadAndInstallApk(String apkUrl, boolean force) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            toast("Allow Husky to install updates, then tap Update now.");
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + getPackageName())));
            return;
        }
        AlertDialog progress = new AlertDialog.Builder(this)
            .setTitle("Downloading update…")
            .setMessage("Please wait while Husky downloads the latest version.")
            .setCancelable(false)
            .create();
        progress.show();
        requests.execute(() -> {
            HttpsURLConnection conn = null;
            try {
                String currentUrl = apkUrl;
                for (int hops = 0; hops < 5; hops++) {
                    conn = (HttpsURLConnection) URI.create(currentUrl).toURL().openConnection();
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(30000);
                    conn.setInstanceFollowRedirects(false);
                    int code = conn.getResponseCode();
                    if (code >= 300 && code < 400) {
                        String next = conn.getHeaderField("Location");
                        conn.disconnect();
                        if (next == null || next.isEmpty()) break;
                        currentUrl = next;
                        continue;
                    }
                    break;
                }
                if (conn == null || conn.getResponseCode() != 200) throw new Exception("Download failed.");
                File outFile = new File(getCacheDir(), "update.apk");
                try (InputStream in = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) != -1) fos.write(buf, 0, n);
                }
                main.post(() -> {
                    progress.dismiss();
                    Uri contentUri = Uri.parse("content://" + ApkFileProvider.AUTHORITY + "/update.apk");
                    Intent install = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(contentUri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(install);
                });
            } catch (Exception e) {
                main.post(() -> {
                    progress.dismiss();
                    toast("Update download failed. Please try again.");
                    if (force) checkForUpdates(false);
                });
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

    // =========================================================================
    // UI HELPERS
    // =========================================================================
    private void applyEdgeToEdgeInsets(View outer, View topBar, int padL, int padT, int padR, int padB) {
        getWindow().getDecorView().setSystemUiVisibility(0);
        getWindow().setStatusBarColor(cBar());
        getWindow().setNavigationBarColor(cBg());
        topBar.setPadding(dp(padL), dp(padT), dp(padR), dp(padB));
        outer.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            var keyboard = insets.getInsets(WindowInsets.Type.ime());
            topBar.setPadding(dp(padL), dp(padT) + bars.top, dp(padR), dp(padB));
            view.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, keyboard.bottom));
            return WindowInsets.CONSUMED;
        });
    }

    private void simpleScreen(String title, String detail) {
        roomsVisible=false;
        viewVersion++;
        showingAccountForm = false;
        hideKeyboard();

        LinearLayout page = column();
        page.setBackgroundColor(cBg());

        LinearLayout header = column();
        header.setBackgroundColor(cBar());
        header.addView(label(title, 22, WHITE, true));
        if (!detail.isEmpty()) header.addView(label(detail, 13, cHeaderSub()));
        page.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root = column();
        root.setPadding(dp(16), dp(14), dp(16), dp(16));
        status = label("", 13, cDanger());
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        scroll.addView(root);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        applyEdgeToEdgeInsets(page, header, 18, 14, 18, 14);
        setContentView(page);
        page.requestApplyInsets();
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
        btn.setTextSize(24);
        btn.setMinWidth(dp(48));
        btn.setMinHeight(dp(48));
        btn.setTextColor(WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setContentDescription(desc);
        btn.setPadding(dp(9), dp(8), dp(9), dp(8));
        btn.setOnClickListener(v -> action.run());
        return btn;
    }

    private TextView overflowAction(Consumer<View> onClick) {
        TextView btn = new TextView(this);
        btn.setText("⋮");
        btn.setTextSize(30);
        btn.setMinWidth(dp(48));
        btn.setMinHeight(dp(48));
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setContentDescription("More options");
        btn.setPadding(dp(8), dp(8), dp(10), dp(8));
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
        view.setTextColor(cInk());
        view.setHintTextColor(cMuted());
        view.setTextSize(15);
        view.setPadding(dp(13), dp(9), dp(13), dp(9));
        view.setMinHeight(dp(46));
        view.setBackground(shape(cCard(), 12));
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
        button.setTextColor(primary ? WHITE : cAccent());
        button.setBackgroundTintList(ColorStateList.valueOf(primary ? PRIMARY_BUTTON : cCard()));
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

    private void runSilent(Request request, Consumer<JSONObject> success, Consumer<Exception> failure) {
        runInternal(request, success, failure, false);
    }

    private void run(Request request, Consumer<JSONObject> success, Consumer<Exception> failure) {
        runInternal(request, success, failure, true);
    }

    private void runInternal(Request request, Consumer<JSONObject> success, Consumer<Exception> failure, boolean showWorking) {
        if (busy || destroyed) return;
        int version = viewVersion;
        busy = true;
        if (showWorking && status != null) {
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
