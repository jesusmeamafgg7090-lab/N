package com.balanco.som;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity implements BalanceSlider.Listener {

    // Chave do Android: -1.0 = tudo na esquerda, 0.0 = centro, 1.0 = tudo na direita
    private static final String MASTER_BALANCE = "master_balance";

    private BalanceSlider slider;
    private LinearLayout permissionBox;
    private boolean errorShown = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(24), dp(24), dp(24));

        TextView title = new TextView(this);
        title.setText("Balanço de som esquerdo/direito");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title, matchWrap());

        TextView subtitle = new TextView(this);
        subtitle.setText("Ajuste o equilíbrio do som entre o lado esquerdo e o direito.");
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        subtitle.setAlpha(0.7f);
        LinearLayout.LayoutParams subLp = matchWrap();
        subLp.topMargin = dp(6);
        root.addView(subtitle, subLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = matchWrap();
        rowLp.topMargin = dp(32);
        row.addView(sideLabel("L"), wrapWrap());

        slider = new BalanceSlider(this);
        slider.setListener(this);
        LinearLayout.LayoutParams sliderLp = new LinearLayout.LayoutParams(0, dp(56), 1f);
        sliderLp.leftMargin = dp(8);
        sliderLp.rightMargin = dp(8);
        row.addView(slider, sliderLp);

        row.addView(sideLabel("R"), wrapWrap());
        root.addView(row, rowLp);

        permissionBox = new LinearLayout(this);
        permissionBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams boxLp = matchWrap();
        boxLp.topMargin = dp(40);

        TextView msg = new TextView(this);
        msg.setText("Para ajustar o balanço, o app precisa da permissão "
                + "\"Modificar configurações do sistema\". Toque no botão, "
                + "ative a opção e volte.");
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        permissionBox.addView(msg, matchWrap());

        Button allow = new Button(this);
        allow.setText("Permitir");
        allow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        LinearLayout.LayoutParams btnLp = wrapWrap();
        btnLp.topMargin = dp(12);
        permissionBox.addView(allow, btnLp);

        root.addView(permissionBox, boxLp);
        return root;
    }

    private TextView sideLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    // O valor fica guardado no Android; aqui só lemos e mostramos no slider
    private void refresh() {
        boolean canWrite = Settings.System.canWrite(this);
        permissionBox.setVisibility(canWrite ? View.GONE : View.VISIBLE);
        slider.setEnabled(canWrite);
        float value = 0f;
        try {
            value = Settings.System.getFloat(getContentResolver(), MASTER_BALANCE, 0f);
        } catch (Exception ignored) {
        }
        slider.setStep(Math.round(value * BalanceSlider.HALF_STEPS));
    }

    @Override
public void onStepChanged(int step) {
        String problem = null;
        try {
            float value = step / (float) BalanceSlider.HALF_STEPS;
            boolean ok = Settings.System.putFloat(getContentResolver(), MASTER_BALANCE, value);
            if (!ok) {
                problem = "putFloat retornou false (o Android recusou gravar).";
            }
        } catch (Exception e) {
            problem = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        if (problem != null && !errorShown) {
            errorShown = true;
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Erro ao aplicar")
                    .setMessage(problem + "\n\nAndroid " + Build.VERSION.RELEASE
                            + " / " + Build.MANUFACTURER + " " + Build.MODEL)
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}

// Slider único L/R: sem número, sem ímã no centro, com encaixes e vibração
class BalanceSlider extends View {

    interface Listener {
        void onStepChanged(int step);
    }

    // Encaixes de cada lado do centro (20 = cada encaixe vale 5%)
    static final int HALF_STEPS = 20;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private final float thumbPadding;
    private final float trackHeight;
    private int step = 0;
    private boolean dragging = false;
    private Listener listener;

    BalanceSlider(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        thumbPadding = 12 * density;
        trackHeight = 4 * density;
        int nightMask = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        boolean night = nightMask == Configuration.UI_MODE_NIGHT_YES;
        int accent = night ? 0xFF7DB2FF : 0xFF3E91FF;
        trackPaint.setColor(night ? 0xFF48484D : 0xFFD3D3D8);
        fillPaint.setColor(accent);
        thumbPaint.setColor(accent);
        centerPaint.setColor(night ? 0xFF9A9AA0 : 0xFF8E8E93);
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setStep(int newStep) {
        int s = Math.max(-HALF_STEPS, Math.min(HALF_STEPS, newStep));
        if (s != step) {
            step = s;
            invalidate();
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        setAlpha(enabled ? 1f : 0.4f);
    }

    @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(
                resolveSize(Math.round(240 * density), widthMeasureSpec),
                resolveSize(Math.round(56 * density), heightMeasureSpec));
        }
    private float trackLeft() {
        return getPaddingLeft() + thumbPadding;
    }

    private float trackRight() {
        return getWidth() - getPaddingRight() - thumbPadding;
    }

    private float xForStep(int s) {
        float fraction = (s + HALF_STEPS) / (float) (2 * HALF_STEPS);
        return trackLeft() + fraction * (trackRight() - trackLeft());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cy = getHeight() / 2f;
        float half = trackHeight / 2f;
        rect.set(trackLeft(), cy - half, trackRight(), cy + half);
        canvas.drawRoundRect(rect, half, half, trackPaint);

        float centerX = xForStep(0);
        float thumbX = xForStep(step);
        if (thumbX != centerX) {
            rect.set(Math.min(centerX, thumbX), cy - half, Math.max(centerX, thumbX), cy + half);
            canvas.drawRect(rect, fillPaint);
        }

        rect.set(centerX - density, cy - 9 * density, centerX + density, cy + 9 * density);
        canvas.drawRoundRect(rect, density, density, centerPaint);

        float radius = (dragging ? 12 : 10) * density;
        canvas.drawCircle(thumbX, cy, radius, thumbPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                dragging = true;
                moveTo(event.getX());
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                moveTo(event.getX());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private void moveTo(float x) {
        float fraction = (x - trackLeft()) / (trackRight() - trackLeft());
        fraction = Math.max(0f, Math.min(1f, fraction));
        int s = Math.round(fraction * 2 * HALF_STEPS) - HALF_STEPS;
        if (s == step) {
            return;
        }
        step = s;
        haptic(s);
        invalidate();
        if (listener != null) {
            listener.onStepChanged(s);
        }
    }

    private void haptic(int s) {
        int type;
        if (s == 0) {
            type = Build.VERSION.SDK_INT >= 30
                    ? HapticFeedbackConstants.CONFIRM
                    : HapticFeedbackConstants.LONG_PRESS;
        } else {
            type = HapticFeedbackConstants.CLOCK_TICK;
        }
        performHapticFeedback(type);
    }
}
