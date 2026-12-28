package com.termux.shared.termux.extrakeys;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.AttributeSet;
import android.util.TypedValue;

import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ScheduledExecutorService;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.HashMap;
import java.util.stream.Collectors;

import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.PopupWindow;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.termux.shared.R;
import com.termux.shared.termux.terminal.io.TerminalExtraKeys;
import com.termux.shared.theme.ThemeUtils;

/**
 * A {@link View} showing extra keys (such as Escape, Ctrl, Alt) not normally available on an Android soft
 * keyboards.
 *
 * To use it, add following to a layout file and import it in your activity layout file or inflate
 * it with a {@link androidx.viewpager.widget.ViewPager}.:
 * {@code
 * <?xml version="1.0" encoding="utf-8"?>
 * <com.termux.shared.termux.extrakeys.ExtraKeysView xmlns:android="http://schemas.android.com/apk/res/android"
 *     android:id="@+id/extra_keys"
 *     style="?android:attr/buttonBarStyle"
 *     android:layout_width="match_parent"
 *     android:layout_height="match_parent"
 *     android:layout_alignParentBottom="true"
 *     android:orientation="horizontal" />
 * }
 *
 * Then in your activity, get its reference by a call to {@link android.app.Activity#findViewById(int)}
 * or {@link LayoutInflater#inflate(int, ViewGroup)} if using {@link androidx.viewpager.widget.ViewPager}.
 * Then call {@link #setExtraKeysViewClient(IExtraKeysView)} and pass it the implementation of
 * {@link IExtraKeysView} so that you can receive callbacks. You can also override other values set
 * in {@link ExtraKeysView#ExtraKeysView(Context, AttributeSet)} by calling the respective functions.
 * If you extend {@link ExtraKeysView}, you can also set them in the constructor, but do call super().
 *
 * After this you will have to make a call to {@link ExtraKeysView#reload(ExtraKeysInfo, float) and pass
 * it the {@link ExtraKeysInfo} to load and display the extra keys. Read its class javadocs for more
 * info on how to create it.
 *
 * Termux app defines the view in res/layout/view_terminal_toolbar_extra_keys and
 * inflates it in TerminalToolbarViewPager.instantiateItem() and sets the {@link ExtraKeysView} client
 * and calls {@link ExtraKeysView#reload(ExtraKeysInfo).
 * The {@link ExtraKeysInfo} is created by TermuxAppSharedProperties.setExtraKeys().
 * Then its got and the view height is adjusted in TermuxActivity.setTerminalToolbarHeight().
 * The client used is TermuxTerminalExtraKeys, which extends
 * {@link TerminalExtraKeys } to handle Termux app specific logic and
 * leave the rest to the super class.
 */
public class ExtraKeysView extends GridLayout {

    /** The client for the {@link ExtraKeysView}. */
    public interface IExtraKeysView {

        /**
         * This is called by {@link ExtraKeysView} when a button is clicked. This is also called
         * for {@link #mRepetitiveKeys} and {@link ExtraKeyButton} that have a popup set.
         * However, this is not called for {@link #mSpecialButtons}, whose state can instead be read
         * via a call to {@link #readSpecialButton(SpecialButton, boolean)}.
         *
         * @param view The view that was clicked.
         * @param buttonInfo The {@link ExtraKeyButton} for the button that was clicked.
         *                   The button may be a {@link ExtraKeyButton#KEY_MACRO} set which can be
         *                   checked with a call to {@link ExtraKeyButton#isMacro()}.
         * @param button The {@link MaterialButton} that was clicked.
         */
        void onExtraKeyButtonClick(View view, ExtraKeyButton buttonInfo, MaterialButton button);

        /**
         * This is called by {@link ExtraKeysView} when a button is clicked so that the client
         * can perform any hepatic feedback. This is only called in the {@link MaterialButton.OnClickListener}
         * and not for every repeat. Its also called for {@link #mSpecialButtons}.
         *
         * @param view The view that was clicked.
         * @param buttonInfo The {@link ExtraKeyButton} for the button that was clicked.
         * @param button The {@link MaterialButton} that was clicked.
         * @return Return {@code true} if the client handled the feedback, otherwise {@code false}
         * so that {@link ExtraKeysView#performExtraKeyButtonHapticFeedback(View, ExtraKeyButton, MaterialButton)}
         * can handle it depending on system settings.
         */
        boolean performExtraKeyButtonHapticFeedback(View view, ExtraKeyButton buttonInfo, MaterialButton button);

    }


    /** Defines the default value for {@link #mButtonTextColor} defined by current theme. */
    public static final int ATTR_BUTTON_TEXT_COLOR = R.attr.extraKeysButtonTextColor;
    /** Defines the default value for {@link #mButtonActiveTextColor} defined by current theme. */
    public static final int ATTR_BUTTON_ACTIVE_TEXT_COLOR = R.attr.extraKeysButtonActiveTextColor;
    /** Defines the default value for {@link #mButtonBackgroundColor} defined by current theme. */
    public static final int ATTR_BUTTON_BACKGROUND_COLOR = R.attr.extraKeysButtonBackgroundColor;
    /** Defines the default value for {@link #mButtonActiveBackgroundColor} defined by current theme. */
    public static final int ATTR_BUTTON_ACTIVE_BACKGROUND_COLOR = R.attr.extraKeysButtonActiveBackgroundColor;

    /** Defines the default fallback value for {@link #mButtonTextColor} if {@link #ATTR_BUTTON_TEXT_COLOR} is undefined. */
    public static final int DEFAULT_BUTTON_TEXT_COLOR = 0xFFFFFFFF;
    /** Defines the default fallback value for {@link #mButtonActiveTextColor} if {@link #ATTR_BUTTON_ACTIVE_TEXT_COLOR} is undefined. */
    public static final int DEFAULT_BUTTON_ACTIVE_TEXT_COLOR = 0xFF80DEEA;
    /** Defines the default fallback value for {@link #mButtonBackgroundColor} if {@link #ATTR_BUTTON_BACKGROUND_COLOR} is undefined. */
    public static final int DEFAULT_BUTTON_BACKGROUND_COLOR = 0x00000000;
    /** Defines the default fallback value for {@link #mButtonActiveBackgroundColor} if {@link #ATTR_BUTTON_ACTIVE_BACKGROUND_COLOR} is undefined. */
    public static final int DEFAULT_BUTTON_ACTIVE_BACKGROUND_COLOR = 0xFF7F7F7F;



    /** Defines the minimum allowed duration in milliseconds for {@link #mLongPressTimeout}. */
    public static final int MIN_LONG_PRESS_DURATION = 200;
    /** Defines the maximum allowed duration in milliseconds for {@link #mLongPressTimeout}. */
    public static final int MAX_LONG_PRESS_DURATION = 3000;
    /** Defines the fallback duration in milliseconds for {@link #mLongPressTimeout}. */
    public static final int FALLBACK_LONG_PRESS_DURATION = 400;

    /** Defines the minimum allowed duration in milliseconds for {@link #mLongPressRepeatDelay}. */
    public static final int MIN_LONG_PRESS__REPEAT_DELAY = 5;
    /** Defines the maximum allowed duration in milliseconds for {@link #mLongPressRepeatDelay}. */
    public static final int MAX_LONG_PRESS__REPEAT_DELAY = 2000;
    /** Defines the default duration in milliseconds for {@link #mLongPressRepeatDelay}. */
    public static final int DEFAULT_LONG_PRESS_REPEAT_DELAY = 80;



    /** The implementation of the {@link IExtraKeysView} that acts as a client for the {@link ExtraKeysView}. */
    protected IExtraKeysView mExtraKeysViewClient;

    /** The map for the {@link SpecialButton} and their {@link SpecialButtonState}. Defaults to
     * the one returned by {@link #getDefaultSpecialButtons(ExtraKeysView)}. */
    protected Map<SpecialButton, SpecialButtonState> mSpecialButtons;

    /** The keys for the {@link SpecialButton} added to {@link #mSpecialButtons}. This is automatically
     * set when the call to {@link #setSpecialButtons(Map)} is made. */
    protected Set<String> mSpecialButtonsKeys;


    /**
     * The list of keys for which auto repeat of key should be triggered if its extra keys button
     * is long pressed. This is done by calling {@link IExtraKeysView#onExtraKeyButtonClick(View, ExtraKeyButton, MaterialButton)}
     * every {@link #mLongPressRepeatDelay} seconds after {@link #mLongPressTimeout} has passed.
     * The default keys are defined by {@link ExtraKeysConstants#PRIMARY_REPETITIVE_KEYS}.
     */
    protected List<String> mRepetitiveKeys;


    /** The text color for the extra keys button. Defaults to {@link #DEFAULT_BUTTON_TEXT_COLOR}. */
    protected int mButtonTextColor;
    /** The text color for the extra keys button when its active.
     * Defaults to {@link #DEFAULT_BUTTON_ACTIVE_TEXT_COLOR}. */
    protected int mButtonActiveTextColor;
    /** The background color for the extra keys button. Defaults to {@link #DEFAULT_BUTTON_BACKGROUND_COLOR}. */
    protected int mButtonBackgroundColor;
    /** The background color for the extra keys button when its active. Defaults to
     * {@link #DEFAULT_BUTTON_ACTIVE_BACKGROUND_COLOR}. */
    protected int mButtonActiveBackgroundColor;

    /** Defines whether text for the extra keys button should be all capitalized automatically. */
    protected boolean mButtonTextAllCaps = true;

    /**
     * Whether the keycap depth (rounded pressed inset) and the popup chevron are drawn. Fed from the
     * `keycap-visuals` property by the activity; the default keeps them on.
     */
    protected boolean mKeycapVisuals = true;

    /** Flat keys draw no depth; outlined keeps the pressed stroke; elevated adds a fill. */
    public static final int KEYCAP_STYLE_FLAT = 0;
    public static final int KEYCAP_STYLE_OUTLINED = 1;
    public static final int KEYCAP_STYLE_ELEVATED = 2;
    public static final int KEYCAP_STYLE_DIVIDED = 3;
    protected int mKeycapStyle = KEYCAP_STYLE_FLAT;

    /** Optional per-role key style; null roles keep the existing default/legacy appearance. */
    @Nullable
    protected ExtraKeysStyle mExtraKeysStyle;

    /** Buttons from the last reload, with their key metadata, for updating on style changes. */
    private final Map<MaterialButton, ExtraKeyButton> mButtonInfos = new IdentityHashMap<>();
    private final Map<MaterialButton, Drawable> mStockBackgrounds = new IdentityHashMap<>();
    private final Map<MaterialButton, ColorStateList> mStockBackgroundTints = new IdentityHashMap<>();
    private final Map<MaterialButton, Float> mBaseTextSizes = new IdentityHashMap<>();
    private final Map<MaterialButton, Typeface> mBaseTypefaces = new IdentityHashMap<>();

    /** Bumped whenever the live style changes so touch restore can tell a stale snapshot. */
    private int mStyleVersion;


    /**
     * Defines the duration in milliseconds before a press turns into a long press. The default
     * duration used is the one returned by a call to {@link ViewConfiguration#getLongPressTimeout()}
     * which will return the system defined duration which can be changed in accessibility settings.
     * The duration must be in between {@link #MIN_LONG_PRESS_DURATION} and {@link #MAX_LONG_PRESS_DURATION},
     * otherwise {@link #FALLBACK_LONG_PRESS_DURATION} is used.
     */
    protected int mLongPressTimeout;

    /**
     * Defines the duration in milliseconds for the delay between trigger of each repeat of
     * {@link #mRepetitiveKeys}. The default value is defined by {@link #DEFAULT_LONG_PRESS_REPEAT_DELAY}.
     * The duration must be in between {@link #MIN_LONG_PRESS__REPEAT_DELAY} and
     * {@link #MAX_LONG_PRESS__REPEAT_DELAY}, otherwise {@link #DEFAULT_LONG_PRESS_REPEAT_DELAY} is used.
     */
    protected int mLongPressRepeatDelay;


    /**
     * The popup window shown if {@link ExtraKeyButton#getPopup()} returns a {@code non-null} value
     * and a swipe up action is done on an extra key.
     */
    protected PopupWindow mPopupWindow;

    protected ScheduledExecutorService mScheduledExecutor;
    protected Handler mHandler;
    protected SpecialButtonsLongHoldRunnable mSpecialButtonsLongHoldRunnable;
    protected int mLongPressCount;


    public ExtraKeysView(Context context, AttributeSet attrs) {
        super(context, attrs);

        setRepetitiveKeys(ExtraKeysConstants.PRIMARY_REPETITIVE_KEYS);
        setSpecialButtons(getDefaultSpecialButtons(this));

        setButtonColors(
            ThemeUtils.getSystemAttrColor(context, ATTR_BUTTON_TEXT_COLOR, DEFAULT_BUTTON_TEXT_COLOR),
            ThemeUtils.getSystemAttrColor(context, ATTR_BUTTON_ACTIVE_TEXT_COLOR, DEFAULT_BUTTON_ACTIVE_TEXT_COLOR),
            ThemeUtils.getSystemAttrColor(context, ATTR_BUTTON_BACKGROUND_COLOR, DEFAULT_BUTTON_BACKGROUND_COLOR),
            ThemeUtils.getSystemAttrColor(context, ATTR_BUTTON_ACTIVE_BACKGROUND_COLOR, DEFAULT_BUTTON_ACTIVE_BACKGROUND_COLOR));

        setLongPressTimeout(ViewConfiguration.getLongPressTimeout());
        setLongPressRepeatDelay(DEFAULT_LONG_PRESS_REPEAT_DELAY);
    }


    /** Get {@link #mExtraKeysViewClient}. */
    public IExtraKeysView getExtraKeysViewClient() {
        return mExtraKeysViewClient;
    }

    /** Set {@link #mExtraKeysViewClient}. */
    public void setExtraKeysViewClient(IExtraKeysView extraKeysViewClient) {
        mExtraKeysViewClient = extraKeysViewClient;
    }


    /** Get {@link #mRepetitiveKeys}. */
    public List<String> getRepetitiveKeys() {
        if (mRepetitiveKeys == null) return null;
        return mRepetitiveKeys.stream().map(String::new).collect(Collectors.toList());
    }

    /** Set {@link #mRepetitiveKeys}. Must not be {@code null}. */
    public void setRepetitiveKeys(@NonNull List<String> repetitiveKeys) {
        mRepetitiveKeys = repetitiveKeys;
    }


    /** Get {@link #mSpecialButtons}. */
    public Map<SpecialButton, SpecialButtonState> getSpecialButtons() {
        if (mSpecialButtons == null) return null;
        return mSpecialButtons.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** Get {@link #mSpecialButtonsKeys}. */
    public Set<String> getSpecialButtonsKeys() {
        if (mSpecialButtonsKeys == null) return null;
        return mSpecialButtonsKeys.stream().map(String::new).collect(Collectors.toSet());
    }

    /** Set {@link #mSpecialButtonsKeys}. Must not be {@code null}. */
    public void setSpecialButtons(@NonNull Map<SpecialButton, SpecialButtonState> specialButtons) {
        mSpecialButtons = specialButtons;
        mSpecialButtonsKeys = this.mSpecialButtons.keySet().stream().map(SpecialButton::getKey).collect(Collectors.toSet());
    }


    /**
     * Set the {@link ExtraKeysView} button colors.
     *
     * @param buttonTextColor The value for {@link #mButtonTextColor}.
     * @param buttonActiveTextColor The value for {@link #mButtonActiveTextColor}.
     * @param buttonBackgroundColor The value for {@link #mButtonBackgroundColor}.
     * @param buttonActiveBackgroundColor The value for {@link #mButtonActiveBackgroundColor}.
     */
    public void setButtonColors(int buttonTextColor, int buttonActiveTextColor, int buttonBackgroundColor, int buttonActiveBackgroundColor) {
        mButtonTextColor = buttonTextColor;
        mButtonActiveTextColor = buttonActiveTextColor;
        mButtonBackgroundColor = buttonBackgroundColor;
        mButtonActiveBackgroundColor = buttonActiveBackgroundColor;
    }


    /** Get {@link #mButtonTextColor}. */
    public int getButtonTextColor() {
        return mButtonTextColor;
    }

    /** Set {@link #mButtonTextColor}. */
    public void setButtonTextColor(int buttonTextColor) {
        mButtonTextColor = buttonTextColor;
    }


    /** Get {@link #mButtonActiveTextColor}. */
    public int getButtonActiveTextColor() {
        return mButtonActiveTextColor;
    }

    /** Set {@link #mButtonActiveTextColor}. */
    public void setButtonActiveTextColor(int buttonActiveTextColor) {
        mButtonActiveTextColor = buttonActiveTextColor;
    }


    /** Get {@link #mButtonBackgroundColor}. */
    public int getButtonBackgroundColor() {
        return mButtonBackgroundColor;
    }

    /** Set {@link #mButtonBackgroundColor}. */
    public void setButtonBackgroundColor(int buttonBackgroundColor) {
        mButtonBackgroundColor = buttonBackgroundColor;
    }


    /** Get {@link #mButtonActiveBackgroundColor}. */
    public int getButtonActiveBackgroundColor() {
        return mButtonActiveBackgroundColor;
    }

    /** Set {@link #mButtonActiveBackgroundColor}. */
    public void setButtonActiveBackgroundColor(int buttonActiveBackgroundColor) {
        mButtonActiveBackgroundColor = buttonActiveBackgroundColor;
    }

    /** Set {@link #mButtonTextAllCaps}. */
    public void setButtonTextAllCaps(boolean buttonTextAllCaps) {
        mButtonTextAllCaps = buttonTextAllCaps;
    }

    /** Turn the keycap depth and popup chevron on or off (the `keycap-visuals` property). */
    public void setKeycapVisuals(boolean keycapVisuals) {
        mKeycapVisuals = keycapVisuals;
    }

    /** Get {@link #mKeycapVisuals}. */
    public boolean getKeycapVisuals() {
        return mKeycapVisuals;
    }

    /** Selects the keycap treatment; [KEYCAP_STYLE_ELEVATED] adds a subtle normal-state fill. */
    public void setKeycapStyle(int keycapStyle) {
        mKeycapStyle = keycapStyle;
        mStyleVersion++;
    }

    /** Get {@link #mKeycapStyle}. */
    public int getKeycapStyle() {
        return mKeycapStyle;
    }

    /** Get {@link #mExtraKeysStyle}. */
    @Nullable
    public ExtraKeysStyle getExtraKeysStyle() {
        return mExtraKeysStyle;
    }

    /**
     * Sets the optional per-role key style. Passing {@code null} restores the legacy/default
     * path. Existing buttons are updated in place where possible; a following reload always
     * rebuilds them from the current style.
     */
    public void setExtraKeysStyle(@Nullable ExtraKeysStyle extraKeysStyle) {
        mExtraKeysStyle = extraKeysStyle;
        mStyleVersion++;
        for (Map.Entry<MaterialButton, ExtraKeyButton> entry : mButtonInfos.entrySet()) {
            MaterialButton button = entry.getKey();
            if (button.getParent() != this) continue;
            ExtraKeyButton info = entry.getValue();
            if (isSpecialButton(info)) {
                applySpecialButtonAppearance(button, info.getKey(), true);
            } else {
                applyNormalButtonRestingAppearance(button, info);
            }
            applyPopupAffordance(button, info);
        }
    }


    /** Get {@link #mLongPressTimeout}. */
    public int getLongPressTimeout() {
        return mLongPressTimeout;
    }

    /** Set {@link #mLongPressTimeout}. */
    public void setLongPressTimeout(int longPressDuration) {
        if (longPressDuration >= MIN_LONG_PRESS_DURATION && longPressDuration <= MAX_LONG_PRESS_DURATION) {
            mLongPressTimeout = longPressDuration;
        } else {
            mLongPressTimeout = FALLBACK_LONG_PRESS_DURATION;
        }
    }

    /** Get {@link #mLongPressRepeatDelay}. */
    public int getLongPressRepeatDelay() {
        return mLongPressRepeatDelay;
    }

    /** Set {@link #mLongPressRepeatDelay}. */
    public void setLongPressRepeatDelay(int longPressRepeatDelay) {
        if (mLongPressRepeatDelay >= MIN_LONG_PRESS__REPEAT_DELAY && mLongPressRepeatDelay <= MAX_LONG_PRESS__REPEAT_DELAY) {
            mLongPressRepeatDelay = longPressRepeatDelay;
        } else {
            mLongPressRepeatDelay = DEFAULT_LONG_PRESS_REPEAT_DELAY;
        }
    }


    /** Get the default map that can be used for {@link #mSpecialButtons}. */
    @NonNull
    public Map<SpecialButton, SpecialButtonState> getDefaultSpecialButtons(ExtraKeysView extraKeysView) {
        return new HashMap<SpecialButton, SpecialButtonState>() {{
            put(SpecialButton.CTRL, new SpecialButtonState(extraKeysView));
            put(SpecialButton.ALT, new SpecialButtonState(extraKeysView));
            put(SpecialButton.SHIFT, new SpecialButtonState(extraKeysView));
            put(SpecialButton.FN, new SpecialButtonState(extraKeysView));
        }};
    }



    /**
     * Reload this instance of {@link ExtraKeysView} with the info passed in {@code extraKeysInfo}.
     *
     * @param extraKeysInfo The {@link ExtraKeysInfo} that defines the necessary info for the extra keys.
     * @param heightPx The height in pixels of the parent surrounding the {@link ExtraKeysView}. It must
     *                 be a single child.
     */
    @SuppressLint("ClickableViewAccessibility")
    public void reload(ExtraKeysInfo extraKeysInfo, float heightPx) {
        if (extraKeysInfo == null)
            return;

        // Drop only the special buttons this instance registered. When several instances share one
        // map (the extra-keys bar renders a second grid page and passes the same map to both, so a
        // modifier toggled on one page applies on the other), clearing the whole list would wipe the
        // other instance's registrations on every reload. Buttons still attached are this instance's
        // children; `null` parents are leftovers of a previous reload of this instance.
        for(SpecialButtonState state : mSpecialButtons.values())
            state.buttons.removeIf(button -> button.getParent() == this || button.getParent() == null);

        removeAllViews();
        mButtonInfos.clear();
        mStockBackgrounds.clear();
        mStockBackgroundTints.clear();
        mBaseTextSizes.clear();
        mBaseTypefaces.clear();

        ExtraKeyButton[][] buttons = extraKeysInfo.getMatrix();

        setRowCount(buttons.length);
        setColumnCount(maximumLength(buttons));

        for (int row = 0; row < buttons.length; row++) {
            for (int col = 0; col < buttons[row].length; col++) {
                final ExtraKeyButton buttonInfo = buttons[row][col];
                final boolean special = isSpecialButton(buttonInfo);

                MaterialButton button;
                if (special) {
                    button = createSpecialButton(buttonInfo.getKey(), true);
                    if (button == null) return;
                } else {
                    button = new MaterialButton(getContext(), null, android.R.attr.buttonBarButtonStyle);
                    mStockBackgrounds.put(button, button.getBackground());
                    mStockBackgroundTints.put(button, button.getBackgroundTintList());
                    mBaseTextSizes.put(button, button.getTextSize());
                    mBaseTypefaces.put(button, button.getTypeface());
                }
                mButtonInfos.put(button, buttonInfo);

                button.setText(buttonInfo.getDisplay());
                button.setAllCaps(mButtonTextAllCaps);
                button.setPadding(0, 0, 0, 0);
                if (!special) applyNormalButtonRestingAppearance(button, buttonInfo);

                // A compound drawable, not a canvas overlay: the key is a MaterialButton and
                // still needs its stock ripple background and text baseline.
                applyPopupAffordance(button, buttonInfo);

                // Snapshot the current resting background/tint at touch down rather than caching the
                // reload-time values in the listener: an in-place setExtraKeysStyle() can replace
                // them before the next press.
                final Drawable[] gestureRestingBackground = new Drawable[1];
                final ColorStateList[] gestureRestingTint = new ColorStateList[1];
                final int[] gestureStyleVersion = new int[1];

                button.setOnClickListener(view -> {
                    performExtraKeyButtonHapticFeedback(view, buttonInfo, button);
                    onAnyExtraKeyButtonClick(view, buttonInfo, button);
                });

                button.setOnTouchListener((view, event) -> {
                    switch (event.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            if (buttonInfo.getPopup() != null) {
                                android.view.ViewParent parent = view.getParent();
                                while (parent != null) {
                                    parent.requestDisallowInterceptTouchEvent(true);
                                    parent = parent.getParent();
                                }
                            }
                            // A popup left over from a cancelled or abandoned gesture must not linger
                            // over the keys.
                            dismissPopupIfAny();
                            gestureRestingBackground[0] = view.getBackground();
                            gestureRestingTint[0] = view.getBackgroundTintList();
                            gestureStyleVersion[0] = mStyleVersion;
                            applyPressedAppearance((MaterialButton) view);
                            // Start long press scheduled executors which will be stopped in next MotionEvent
                            startScheduledExecutors(view, buttonInfo, button);
                            return true;

                        case MotionEvent.ACTION_MOVE:
                            if (buttonInfo.getPopup() != null) {
                                // Show popup on swipe up
                                if (mPopupWindow == null && event.getY() < 0) {
                                    stopScheduledExecutors();
                                    restoreTouchRestingAppearance(
                                        (MaterialButton) view, buttonInfo,
                                        gestureRestingBackground[0], gestureRestingTint[0],
                                        gestureStyleVersion[0]);
                                    showPopup(view, buttonInfo.getPopup());
                                }
                                if (mPopupWindow != null && event.getY() > 0) {
                                    applyPressedAppearance((MaterialButton) view);
                                    dismissPopup();
                                }
                            }
                            return true;

                        case MotionEvent.ACTION_CANCEL:
                            restoreTouchRestingAppearance(
                                (MaterialButton) view, buttonInfo,
                                gestureRestingBackground[0], gestureRestingTint[0],
                                gestureStyleVersion[0]);
                            stopScheduledExecutors();
                            return true;

                        case MotionEvent.ACTION_UP:
                            // Restore the resting look exactly so a gesture can never leave the
                            // key painted. A style changed mid-press is restored from the live
                            // style rather than the press-start snapshot.
                            restoreTouchRestingAppearance(
                                (MaterialButton) view, buttonInfo,
                                gestureRestingBackground[0], gestureRestingTint[0],
                                gestureStyleVersion[0]);
                            stopScheduledExecutors();
                            // If ACTION_UP up was not from a repetitive key or was with a key with a popup button
                            if (mLongPressCount == 0 || mPopupWindow != null) {
                                // Trigger popup button click if swipe up complete
                                if (mPopupWindow != null) {
                                    dismissPopup();
                                    if (buttonInfo.getPopup() != null) {
                                        onAnyExtraKeyButtonClick(view, buttonInfo.getPopup(), button);
                                    }
                                } else {
                                    view.performClick();
                                }
                            }
                            return true;

                        default:
                            return true;
                    }
                });

                LayoutParams param = new GridLayout.LayoutParams();
                param.width = 0;
                param.height = 0;
                int gutter = keycapGutterPx(mKeycapStyle, getResources().getDisplayMetrics().density);
                // Only interior edges separate keys; a trailing gutter would leave a seam at the
                // bar's own edge.
                int rightGutter = col == buttons[row].length - 1 ? 0 : gutter;
                int bottomGutter = row == buttons.length - 1 ? 0 : gutter;
                param.setMargins(0, 0, rightGutter, bottomGutter);
                param.columnSpec = GridLayout.spec(col, GridLayout.FILL, 1.f);
                param.rowSpec = GridLayout.spec(row, GridLayout.FILL, 1.f);
                button.setLayoutParams(param);

                addView(button);
            }
        }
    }


    public void onExtraKeyButtonClick(View view, ExtraKeyButton buttonInfo, MaterialButton button) {
        if (mExtraKeysViewClient != null)
            mExtraKeysViewClient.onExtraKeyButtonClick(view, buttonInfo, button);
    }

    public void performExtraKeyButtonHapticFeedback(View view, ExtraKeyButton buttonInfo, MaterialButton button) {
        if (mExtraKeysViewClient != null) {
            // If client handled the feedback, then just return
            if (mExtraKeysViewClient.performExtraKeyButtonHapticFeedback(view, buttonInfo, button))
                return;
        }

        if (Settings.System.getInt(getContext().getContentResolver(),
            Settings.System.HAPTIC_FEEDBACK_ENABLED, 0) != 0) {

            button.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }



    public void onAnyExtraKeyButtonClick(View view, @NonNull ExtraKeyButton buttonInfo, MaterialButton button) {
        if (isSpecialButton(buttonInfo)) {
            if (mLongPressCount > 0) return;
            SpecialButtonState state = mSpecialButtons.get(SpecialButton.valueOf(buttonInfo.getKey()));
            if (state == null) return;

            // Toggle active state and disable lock state if new state is not active
            state.setIsActive(!state.isActive);
            if (!state.isActive)
                state.setIsLocked(false);
        } else {
            onExtraKeyButtonClick(view, buttonInfo, button);
        }
    }


    public void startScheduledExecutors(View view, ExtraKeyButton buttonInfo, MaterialButton button) {
        stopScheduledExecutors();
        mLongPressCount = 0;
        if (mRepetitiveKeys.contains(buttonInfo.getKey())) {
            // Auto repeat key if long pressed until ACTION_UP stops it by calling stopScheduledExecutors.
            // Currently, only one (last) repeat key can run at a time. Old ones are stopped.
            mScheduledExecutor = Executors.newSingleThreadScheduledExecutor();
            mScheduledExecutor.scheduleWithFixedDelay(() -> {
                mLongPressCount++;
                onExtraKeyButtonClick(view, buttonInfo, button);
            }, mLongPressTimeout, mLongPressRepeatDelay, TimeUnit.MILLISECONDS);
        } else if (isSpecialButton(buttonInfo)) {
            // Lock the key if long pressed by running mSpecialButtonsLongHoldRunnable after
            // waiting for mLongPressTimeout milliseconds. If user does not long press, then the
            // ACTION_UP triggered will cancel the runnable by calling stopScheduledExecutors before
            // it has a chance to run.
            SpecialButtonState state = mSpecialButtons.get(SpecialButton.valueOf(buttonInfo.getKey()));
            if (state == null) return;
            if (mHandler == null)
                mHandler = new Handler(Looper.getMainLooper());
            mSpecialButtonsLongHoldRunnable = new SpecialButtonsLongHoldRunnable(state);
            mHandler.postDelayed(mSpecialButtonsLongHoldRunnable, mLongPressTimeout);
        }
    }

    public void stopScheduledExecutors() {
        if (mScheduledExecutor != null) {
            mScheduledExecutor.shutdownNow();
            mScheduledExecutor = null;
        }

        if (mSpecialButtonsLongHoldRunnable != null && mHandler != null) {
            mHandler.removeCallbacks(mSpecialButtonsLongHoldRunnable);
            mSpecialButtonsLongHoldRunnable = null;
        }
    }

    public class SpecialButtonsLongHoldRunnable implements Runnable {
        public final SpecialButtonState mState;

        public SpecialButtonsLongHoldRunnable(SpecialButtonState state) {
            mState = state;
        }

        public void run() {
            // Toggle active and lock state
            mState.setIsLocked(!mState.isActive);
            mState.setIsActive(!mState.isActive);
            mLongPressCount++;
        }
    }



    void showPopup(View view, ExtraKeyButton extraButton) {
        int width = view.getMeasuredWidth();
        int height = view.getMeasuredHeight();
        final Drawable defaultButtonBackground = view.getBackground();
        final ColorStateList defaultButtonBackgroundTint = view.getBackgroundTintList();
        MaterialButton button;
        if (isSpecialButton(extraButton)) {
            button = createSpecialButton(extraButton.getKey(), false);
            if (button == null) return;
            forgetButtonRecords(button);
        } else {
            button = new MaterialButton(getContext(), null, android.R.attr.buttonBarButtonStyle);
            button.setTextColor(mButtonTextColor);
        }
        button.setText(extraButton.getDisplay());
        button.setAllCaps(mButtonTextAllCaps);
        button.setPadding(0, 0, 0, 0);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinimumHeight(0);
        button.setWidth(width);
        button.setHeight(height);
        // Match how extra keys are colored/styled
        if (defaultButtonBackground != null) {
            button.setBackground(copyDrawableForPopup(defaultButtonBackground));
            button.setBackgroundTintList(defaultButtonBackgroundTint);
        } else {
            button.setBackground(new ColorDrawable(mButtonBackgroundColor));
            button.setBackgroundTintList(null);
        }
        ExtraKeysStyle.KeyStyle popupStyle = popupKeyStyle();
        if (popupStyle != null) {
            button.setTextColor(popupStyle.contentColor);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, popupStyle.textSizeSp);
            button.setBackground(keycapBackground(popupStyle));
            button.setBackgroundTintList(null);
        }
        mPopupWindow = new PopupWindow(this);
        mPopupWindow.setWidth(LayoutParams.WRAP_CONTENT);
        mPopupWindow.setHeight(LayoutParams.WRAP_CONTENT);
        mPopupWindow.setContentView(button);
        mPopupWindow.setOutsideTouchable(true);
        mPopupWindow.setFocusable(false);
        mPopupWindow.showAsDropDown(view, 0, -2 * height);
    }

    public void dismissPopup() {
        mPopupWindow.setContentView(null);
        mPopupWindow.dismiss();
        mPopupWindow = null;
    }

    /** Dismiss the popup window if one is shown. */
    private void dismissPopupIfAny() {
        if (mPopupWindow != null) dismissPopup();
    }

    /** Copies the source keycap for the popup, preserving the chamfered subclass. */
    private static Drawable copyDrawableForPopup(Drawable background) {
        if (background instanceof ChamferedKeycapDrawable) {
            return ((ChamferedKeycapDrawable) background).copy();
        }
        Drawable.ConstantState state = background.getConstantState();
        return state != null ? state.newDrawable() : background;
    }

    /** Drops stock-appearance records for a temporary button such as the popup's special key. */
    private void forgetButtonRecords(MaterialButton button) {
        mStockBackgrounds.remove(button);
        mStockBackgroundTints.remove(button);
        mBaseTextSizes.remove(button);
        mBaseTypefaces.remove(button);
    }

    /** Restores the resting appearance after a press or cancelled popup gesture. */
    private void restoreTouchRestingAppearance(
        MaterialButton button,
        ExtraKeyButton buttonInfo,
        @Nullable Drawable snapshotBackground,
        @Nullable ColorStateList snapshotTint,
        int snapshotStyleVersion
    ) {
        if (snapshotStyleVersion == mStyleVersion) {
            button.setBackground(snapshotBackground);
            button.setBackgroundTintList(snapshotTint);
            restoreRestingForeground(button, buttonInfo);
            return;
        }
        if (isSpecialButton(buttonInfo)) {
            applySpecialButtonAppearance(button, buttonInfo.getKey(), false);
        } else {
            applyNormalButtonRestingAppearance(button, buttonInfo);
        }
        applyPopupAffordance(button, buttonInfo);
    }

    /** Refreshes a key's popup affordance after its current text color changed. */
    void refreshPopupAffordance(MaterialButton button) {
        ExtraKeyButton buttonInfo = mButtonInfos.get(button);
        if (buttonInfo != null) applyPopupAffordance(button, buttonInfo);
    }

    @Override
    protected void onDetachedFromWindow() {
        stopScheduledExecutors();
        dismissPopupIfAny();
        super.onDetachedFromWindow();
    }



    /** Check whether a {@link ExtraKeyButton} is a {@link SpecialButton}. */
    public boolean isSpecialButton(ExtraKeyButton button) {
        return mSpecialButtonsKeys.contains(button.getKey());
    }

    /**
     * Read whether {@link SpecialButton} registered in {@link #mSpecialButtons} is active or not.
     *
     * @param specialButton The {@link SpecialButton} to read.
     * @param autoSetInActive Set to {@code true} if {@link SpecialButtonState#isActive} should be
     *                        set {@code false} if button is not locked.
     * @return Returns {@code null} if button does not exist in {@link #mSpecialButtons}. If button
     *         exists, then returns {@code true} if the button is created in {@link ExtraKeysView}
     *         and is active, otherwise {@code false}.
     */
    @Nullable
    public Boolean readSpecialButton(SpecialButton specialButton, boolean autoSetInActive) {
        SpecialButtonState state = mSpecialButtons.get(specialButton);
        if (state == null) return null;

        if (!state.isCreated || !state.isActive)
            return false;

        // Disable active state only if not locked
        if (autoSetInActive && !state.isLocked)
            state.setIsActive(false);

        return true;
    }

    /**
     * The pressed key background: the active colour as a rounded rect inset by a hairline darker
     * edge, so a press reads as a keycap going down rather than a flat colour swap.
     */
    private GradientDrawable pressedBackground() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(mButtonActiveBackgroundColor);
        float radius = dpToPx(4);
        drawable.setCornerRadius(radius);
        if (mKeycapVisuals) {
            int edge = Math.max(1, Math.round(dpToPx(1)));
            drawable.setStroke(edge, darken(mButtonActiveBackgroundColor, 0.72f));
        }
        return drawable;
    }

    @Nullable
    private ExtraKeysStyle.KeyStyle normalStyle() {
        return mExtraKeysStyle != null ? mExtraKeysStyle.normalKey : null;
    }

    @Nullable
    private ExtraKeysStyle.KeyStyle modifierStyle() {
        return mExtraKeysStyle != null ? mExtraKeysStyle.modifierKey : null;
    }

    @Nullable
    private ExtraKeysStyle.KeyStyle activeModifierStyle() {
        return mExtraKeysStyle != null ? mExtraKeysStyle.modifierActiveKey : null;
    }

    @Nullable
    private ExtraKeysStyle.KeyStyle pressedStyle() {
        return mExtraKeysStyle != null ? mExtraKeysStyle.pressedKey : null;
    }

    @Nullable
    private ExtraKeysStyle.KeyStyle popupKeyStyle() {
        return mExtraKeysStyle != null ? mExtraKeysStyle.popupKey : null;
    }

    private void applyNormalButtonRestingAppearance(MaterialButton button, ExtraKeyButton buttonInfo) {
        float density = getResources().getDisplayMetrics().density;
        button.setElevation(keycapElevationPx(mKeycapStyle, density));
        ExtraKeysStyle.KeyStyle style = normalStyle();
        if (style != null) {
            button.setTextColor(style.contentColor);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, style.textSizeSp);
            button.setBackground(keycapBackground(style));
            button.setBackgroundTintList(null);
            return;
        }
        button.setTextColor(mButtonTextColor);
        restoreBaseTextSize(button);
        if (mKeycapStyle == KEYCAP_STYLE_FLAT) {
            Drawable stock = mStockBackgrounds.get(button);
            if (stock != null) button.setBackground(stock);
            button.setBackgroundTintList(mStockBackgroundTints.get(button));
        } else {
            button.setBackground(keycapBackground(false));
            button.setBackgroundTintList(null);
        }
    }

    /**
     * Applies the modifier resting/active appearance and records the resting cap, so a special
     * button cleared after being active restores the styled cap rather than the stock pill.
     */
    private void applySpecialButtonAppearance(MaterialButton button, String buttonKey, boolean captureDefault) {
        SpecialButtonState state = mSpecialButtons.get(SpecialButton.valueOf(buttonKey));
        if (state == null) return;
        float density = getResources().getDisplayMetrics().density;
        button.setElevation(keycapElevationPx(mKeycapStyle, density));

        ExtraKeysStyle.KeyStyle resting = modifierStyle();
        Drawable restingBackground;
        ColorStateList restingTint;
        if (resting != null) {
            restingBackground = keycapBackground(resting);
            restingTint = null;
        } else if (mKeycapStyle == KEYCAP_STYLE_FLAT) {
            restingBackground = mStockBackgrounds.get(button);
            restingTint = mStockBackgroundTints.get(button);
        } else {
            restingBackground = keycapBackground(false);
            restingTint = null;
        }
        if (captureDefault) {
            state.defaultBackgrounds.put(button, restingBackground);
            state.defaultBackgroundTints.put(button, restingTint);
        }

        boolean active = state.isActive;
        button.setTextColor(specialButtonTextColor(active));
        applySpecialButtonTextSize(button, active);
        applySpecialButtonTypeface(button, active);
        if (active) {
            button.setBackground(activeSpecialButtonBackground());
            button.setBackgroundTintList(null);
        } else {
            if (restingBackground != null) button.setBackground(restingBackground);
            button.setBackgroundTintList(restingTint);
        }
    }

    int specialButtonTextColor(boolean active) {
        if (active) {
            ExtraKeysStyle.KeyStyle activeStyle = effectiveActiveModifierStyle();
            if (activeStyle != null) return activeStyle.contentColor;
            return mButtonActiveTextColor;
        }
        ExtraKeysStyle.KeyStyle resting = modifierStyle();
        return resting != null ? resting.contentColor : mButtonTextColor;
    }

    void applySpecialButtonTextSize(MaterialButton button, boolean active) {
        ExtraKeysStyle.KeyStyle style;
        if (active) {
            style = effectiveActiveModifierStyle();
        } else {
            style = modifierStyle();
        }
        if (style != null) {
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, style.textSizeSp);
        } else {
            restoreBaseTextSize(button);
        }
    }

    /** Ring stroke width for a styled active modifier, in dp. */
    private static final float ACTIVE_RING_WIDTH_DP = 2f;

    /**
     * Resolves the active modifier cap while guaranteeing it reads differently from the resting
     * cap. A custom active role that only repeats the resting colours inherits the theme's
     * high-contrast active fill/text and a visible ring; a genuinely distinct custom style keeps
     * its own colours and shape. Returns null when no modifier role style is set at all.
     */
    @Nullable
    private ExtraKeysStyle.KeyStyle effectiveActiveModifierStyle() {
        ExtraKeysStyle.KeyStyle active = activeModifierStyle();
        ExtraKeysStyle.KeyStyle resting = modifierStyle();
        if (active == null && resting == null) return null;
        if (active == null) {
            return new ExtraKeysStyle.KeyStyle(
                mButtonActiveBackgroundColor,
                mButtonActiveTextColor,
                mButtonActiveTextColor,
                ACTIVE_RING_WIDTH_DP,
                resting.cutCorners,
                resting.cornerRadiusDp,
                resting.textSizeSp);
        }
        int fill = active.fillColor;
        int content = active.contentColor;
        int outline = active.outlineColor;
        float outlineWidth = active.outlineWidthDp;
        if (resting != null) {
            boolean sameFill = active.fillColor == resting.fillColor;
            boolean sameContent = active.contentColor == resting.contentColor;
            boolean sameOutline = outlineWidth <= 0f
                || (active.outlineColor == resting.outlineColor
                    && outlineWidth <= resting.outlineWidthDp);
            if (sameFill && sameContent && sameOutline) {
                return new ExtraKeysStyle.KeyStyle(
                    mButtonActiveBackgroundColor,
                    mButtonActiveTextColor,
                    mButtonActiveTextColor,
                    ACTIVE_RING_WIDTH_DP,
                    active.cutCorners,
                    active.cornerRadiusDp,
                    active.textSizeSp);
            }
            if (sameOutline) {
                outline = content;
                outlineWidth = ACTIVE_RING_WIDTH_DP;
            }
        } else if (outlineWidth <= 0f) {
            outline = content;
            outlineWidth = ACTIVE_RING_WIDTH_DP;
        }
        return new ExtraKeysStyle.KeyStyle(
            fill,
            content,
            outline,
            outlineWidth,
            active.cutCorners,
            active.cornerRadiusDp,
            active.textSizeSp);
    }

    Drawable activeSpecialButtonBackground() {
        ExtraKeysStyle.KeyStyle activeStyle = effectiveActiveModifierStyle();
        if (activeStyle != null) return keycapBackground(activeStyle);
        return activeKeycapBackground();
    }

    private void restoreBaseTextSize(MaterialButton button) {
        Float base = mBaseTextSizes.get(button);
        if (base != null) button.setTextSize(TypedValue.COMPLEX_UNIT_PX, base);
    }

    /** Bolds an active special key label and restores the button's original typeface when cleared. */
    void applySpecialButtonTypeface(MaterialButton button, boolean active) {
        if (active) {
            button.setTypeface(Typeface.DEFAULT_BOLD);
        } else {
            Typeface base = mBaseTypefaces.get(button);
            if (base != null) button.setTypeface(base);
        }
    }

    private void applyPressedAppearance(MaterialButton button) {
        ExtraKeysStyle.KeyStyle pressed = pressedStyle();
        if (pressed != null) {
            button.setBackground(keycapBackground(pressed));
            button.setBackgroundTintList(null);
            button.setTextColor(pressed.contentColor);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, pressed.textSizeSp);
            return;
        }
        ExtraKeyButton info = mButtonInfos.get(button);
        ExtraKeysStyle.KeyStyle resting = info != null && isSpecialButton(info)
            ? modifierStyle() : normalStyle();
        if (resting != null) {
            button.setBackground(keycapBackground(resting));
            button.setBackgroundTintList(null);
            button.setTextColor(resting.contentColor);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, resting.textSizeSp);
            return;
        }
        button.setBackground(pressedBackground());
        button.setBackgroundTintList(null);
    }

    private void restoreRestingForeground(MaterialButton button, ExtraKeyButton buttonInfo) {
        if (isSpecialButton(buttonInfo)) {
            SpecialButtonState state = mSpecialButtons.get(SpecialButton.valueOf(buttonInfo.getKey()));
            boolean active = state != null && state.isActive;
            button.setTextColor(specialButtonTextColor(active));
            applySpecialButtonTextSize(button, active);
            applySpecialButtonTypeface(button, active);
            return;
        }
        ExtraKeysStyle.KeyStyle style = normalStyle();
        if (style != null) {
            button.setTextColor(style.contentColor);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, style.textSizeSp);
        } else {
            button.setTextColor(mButtonTextColor);
            restoreBaseTextSize(button);
        }
    }

    /**
     * The active background for a special button, in the selected style. Flat keeps the historical
     * square shape; every other style paints the cap's own shape. All styles add a contrasting
     * outline ring so a toggled modifier reads clearly at a glance.
     */
    Drawable activeKeycapBackground() {
        if (mKeycapStyle == KEYCAP_STYLE_FLAT) {
            return activeKeycapBackground(0f);
        }
        return keycapBackground(true);
    }

    /** The contrast ring stroke width for an active modifier keycap, in pixels. */
    static int activeRingWidthPx(float density) {
        return Math.max(1, Math.round(ACTIVE_RING_WIDTH_DP * density));
    }

    /** A solid active keycap fill with the contrasting active-label ring. */
    private GradientDrawable activeKeycapBackground(float cornerRadiusPx) {
        GradientDrawable cap = new GradientDrawable();
        cap.setShape(GradientDrawable.RECTANGLE);
        cap.setCornerRadius(cornerRadiusPx);
        cap.setColor(mButtonActiveBackgroundColor);
        cap.setStroke(activeRingWidthPx(getResources().getDisplayMetrics().density),
            mButtonActiveTextColor);
        return cap;
    }

    /** The resting or active cap for the selected style; callers handle [KEYCAP_STYLE_FLAT]. */
    private GradientDrawable keycapBackground(boolean active) {
        if (active) return activeKeycapBackground(dpToPx(4));
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable cap = new GradientDrawable();
        cap.setShape(GradientDrawable.RECTANGLE);
        cap.setCornerRadius(dpToPx(4));
        if (mKeycapStyle == KEYCAP_STYLE_OUTLINED) {
            cap.setColor(Color.TRANSPARENT);
            cap.setStroke(keycapStrokeWidthPx(mKeycapStyle, density),
                darken(mButtonActiveBackgroundColor, 0.72f));
        } else {
            cap.setColor(Color.argb(0x33, Color.red(mButtonActiveBackgroundColor),
                Color.green(mButtonActiveBackgroundColor), Color.blue(mButtonActiveBackgroundColor)));
        }
        return cap;
    }

    /** The cap for a concrete role style: rounded or chamfered with optional outline. */
    private Drawable keycapBackground(ExtraKeysStyle.KeyStyle style) {
        float density = getResources().getDisplayMetrics().density;
        int strokePx = style.outlineWidthDp > 0f
            ? Math.max(1, Math.round(dpToPx(style.outlineWidthDp)))
            : 0;
        float radiusPx = dpToPx(style.cornerRadiusDp);
        if (style.cutCorners) {
            return new ChamferedKeycapDrawable(style.fillColor, style.outlineColor, strokePx, radiusPx);
        }
        GradientDrawable cap = new GradientDrawable();
        cap.setShape(GradientDrawable.RECTANGLE);
        cap.setColor(style.fillColor);
        cap.setCornerRadius(radiusPx);
        if (strokePx > 0) cap.setStroke(strokePx, style.outlineColor);
        return cap;
    }

    /** Fraction of the requested radius a chamfer cuts, matching the Compose shell's rule. */
    private static final float CHAMFER_RATIO = 0.655f;

    /**
     * The chamfer, in pixels, for a requested corner radius of [radiusPx] on a keycap whose
     * shorter side is [minSidePx]: clamps the radius to half the shorter side first, as rounded
     * corners do, then cuts by 0.655 times the clamped radius and caps one pixel below half the
     * shorter side so opposite cuts never meet.
     */
    static float chamferCutPx(float radiusPx, float minSidePx) {
        float halfSide = Math.max(0f, minSidePx / 2f);
        float cut = Math.min(Math.max(0f, radiusPx), halfSide) * CHAMFER_RATIO;
        return Math.min(cut, Math.max(0f, halfSide - 1f));
    }

    /** A chamfered keycap; still a GradientDrawable so callers can read its fill colour. */
    private static final class ChamferedKeycapDrawable extends GradientDrawable {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int fillColor;
        private final int outlineColor;
        private final float radiusPx;
        private final int strokeWidthPx;
        private final float strokeInsetPx;

        ChamferedKeycapDrawable(int fillColor, int outlineColor, int strokeWidthPx, float radiusPx) {
            super();
            this.fillColor = fillColor;
            this.outlineColor = outlineColor;
            this.radiusPx = Math.max(0f, radiusPx);
            this.strokeWidthPx = strokeWidthPx;
            this.strokeInsetPx = chamferStrokeInsetPx(strokeWidthPx);
            setShape(GradientDrawable.RECTANGLE);
            setColor(fillColor);
            setCornerRadius(this.radiusPx);
            if (strokeWidthPx > 0) setStroke(strokeWidthPx, outlineColor);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokeWidthPx);
            strokePaint.setColor(outlineColor);
        }

        ChamferedKeycapDrawable copy() {
            return new ChamferedKeycapDrawable(fillColor, outlineColor, strokeWidthPx, radiusPx);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect bounds = getBounds();
            float left = bounds.left;
            float top = bounds.top;
            float right = bounds.right;
            float bottom = bounds.bottom;
            float cutPx = chamferCutPx(radiusPx, Math.min(right - left, bottom - top));
            canvas.drawPath(chamferPath(left, top, right, bottom, cutPx), fillPaint);
            if (strokeWidthPx > 0) {
                canvas.drawPath(
                    chamferPath(
                        left + strokeInsetPx, top + strokeInsetPx,
                        right - strokeInsetPx, bottom - strokeInsetPx, cutPx),
                    strokePaint);
            }
        }
    }

    /** Half the stroke width, so an inset outline keeps its full width inside the bounds. */
    static float chamferStrokeInsetPx(int strokeWidthPx) {
        return strokeWidthPx / 2f;
    }

    private static Path chamferPath(float left, float top, float right, float bottom, float cutPx) {
        float cut = Math.max(0f, Math.min(cutPx, Math.min(right - left, bottom - top) / 2f));
        Path path = new Path();
        path.moveTo(left + cut, top);
        path.lineTo(right - cut, top);
        path.lineTo(right, top + cut);
        path.lineTo(right, bottom - cut);
        path.lineTo(right - cut, bottom);
        path.lineTo(left + cut, bottom);
        path.lineTo(left, bottom - cut);
        path.lineTo(left, top + cut);
        path.close();
        return path;
    }

    /** The gutter between divided keycaps, in pixels; no other style separates keys. */
    static int keycapGutterPx(int keycapStyle, float density) {
        return keycapStyle == KEYCAP_STYLE_DIVIDED ? Math.max(1, Math.round(density)) : 0;
    }

    /** The resting lift of an elevated keycap, in pixels; no other style lifts a key. */
    static float keycapElevationPx(int keycapStyle, float density) {
        return keycapStyle == KEYCAP_STYLE_ELEVATED ? Math.max(1f, density) : 0f;
    }

    /** The resting stroke of an outlined keycap, in pixels; no other style strokes a key. */
    static int keycapStrokeWidthPx(int keycapStyle, float density) {
        return keycapStyle == KEYCAP_STYLE_OUTLINED ? Math.max(1, Math.round(density)) : 0;
    }

    private float dpToPx(float dp) {
        return dp * getResources().getDisplayMetrics().density;
    }

    private static int darken(int color, float factor) {
        return Color.argb(
            Color.alpha(color),
            Math.round(Color.red(color) * factor),
            Math.round(Color.green(color) * factor),
            Math.round(Color.blue(color) * factor));
    }

    /** Installs or refreshes the popup affordance using the key's current content color. */
    private void applyPopupAffordance(MaterialButton button, ExtraKeyButton buttonInfo) {
        if (!mKeycapVisuals || !ExtraKeysAffordance.showsPopupChevron(buttonInfo)) return;
        int affordanceColor = button.getCurrentTextColor();
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(
            null, null, popupAffordanceDrawable(buttonInfo, affordanceColor), null);
        button.setCompoundDrawablePadding(Math.round(dpToPx(1)));
    }

    /**
     * The corner affordance for a key with a popup: the popup's own display text when it is short
     * enough to read at keycap size, otherwise the chevron that only marks a popup exists.
     */
    private Drawable popupAffordanceDrawable(ExtraKeyButton buttonInfo, int color) {
        String badge = ExtraKeysAffordance.popupBadge(buttonInfo, 3);
        if (badge != null)
            return new PopupBadgeDrawable(badge, color, Math.round(dpToPx(9)));
        return new PopupChevronDrawable(color, Math.round(dpToPx(6)));
    }

    /** The popup's short display text, drawn in the key's end corner. */
    private static final class PopupBadgeDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String text;
        private final int widthPx;
        private final int heightPx;

        PopupBadgeDrawable(String text, int color, int heightPx) {
            this.text = text;
            this.heightPx = Math.max(1, heightPx);
            paint.setColor(color);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(this.heightPx * 0.8f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            int padding = Math.max(1, this.heightPx / 5);
            this.widthPx = Math.max(1, Math.round(paint.measureText(text)) + 2 * padding);
            setBounds(0, 0, widthPx, this.heightPx);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect bounds = getBounds();
            float baseline = bounds.exactCenterY() - (paint.ascent() + paint.descent()) / 2f;
            canvas.drawText(text, bounds.exactCenterX(), baseline, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public int getIntrinsicWidth() {
            return widthPx;
        }

        @Override
        public int getIntrinsicHeight() {
            return heightPx;
        }
    }

    /** A small chevron in the key's end corner, marking a key that opens a popup on swipe up. */
    private static final class PopupChevronDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int sizePx;

        PopupChevronDrawable(int color, int sizePx) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            this.sizePx = Math.max(1, sizePx);
            setBounds(0, 0, this.sizePx, this.sizePx);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect bounds = getBounds();
            float w = bounds.width();
            float h = bounds.height();
            paint.setStrokeWidth(Math.max(1f, w / 6f));
            float left = bounds.exactCenterX() - w / 4f;
            float right = bounds.exactCenterX() + w / 4f;
            float top = bounds.exactCenterY() - h / 6f;
            float bottom = bounds.exactCenterY() + h / 6f;
            canvas.drawLine(left, top, bounds.exactCenterX(), bottom, paint);
            canvas.drawLine(bounds.exactCenterX(), bottom, right, top, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public int getIntrinsicWidth() {
            return sizePx;
        }

        @Override
        public int getIntrinsicHeight() {
            return sizePx;
        }
    }

    public MaterialButton createSpecialButton(String buttonKey, boolean needUpdate) {
        SpecialButtonState state = mSpecialButtons.get(SpecialButton.valueOf(buttonKey));
        if (state == null) return null;
        state.setIsCreated(true);
        MaterialButton button = new MaterialButton(getContext(), null, android.R.attr.buttonBarButtonStyle);
        mStockBackgrounds.put(button, button.getBackground());
        mStockBackgroundTints.put(button, button.getBackgroundTintList());
        mBaseTextSizes.put(button, button.getTextSize());
        mBaseTypefaces.put(button, button.getTypeface());
        if (needUpdate) state.buttons.add(button);
        applySpecialButtonAppearance(button, buttonKey, needUpdate);
        return button;
    }



    /**
     * General util function to compute the longest column length in a matrix.
     */
    public static int maximumLength(Object[][] matrix) {
        int m = 0;
        for (Object[] row : matrix)
            m = Math.max(m, row.length);
        return m;
    }

}
