package edu.hitsz.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * 科技风背景：深空渐变 + 透视网格 + 自上而下循环的扫描线 + 星点。
 * 纯代码绘制，不依赖图片，任何分辨率都清晰。
 */
public class TechBackgroundView extends View {

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scanPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** 扫描线进度 0~1 */
    private float phase = 0f;
    /** 网格横向间距（像素），在 onSizeChanged 里按宽度算 */
    private float gridStep = 0f;

    public TechBackgroundView(Context context) {
        this(context, null);
    }

    public TechBackgroundView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        gridPaint.setColor(0x2235C8FF);
        gridPaint.setStrokeWidth(1.2f);
        scanPaint.setColor(0x1FFFFFFF);
        starPaint.setColor(0x66E8F8FF);
        starPaint.setStrokeWidth(2f);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        gridStep = w / 8f;
        bgPaint.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFF02060F, 0xFF07182E, 0xFF0A2540, 0xFF01040B},
                new float[]{0f, 0.35f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        glowPaint.setShader(new RadialGradient(w * 0.5f, h * 0.18f, w * 1.1f,
                new int[]{0x3335C8FF, 0x00000000}, null, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        canvas.drawRect(0, 0, w, h, bgPaint);
        canvas.drawRect(0, 0, w, h, glowPaint);

        // 竖向网格与横向网格（横向线越往下越密，做出一点纵深）
        for (float x = 0; x <= w; x += gridStep) {
            canvas.drawLine(x, 0, x, h, gridPaint);
        }
        float y = h * 0.30f;
        float gap = gridStep * 1.1f;
        while (y < h) {
            canvas.drawLine(0, y, w, y, gridPaint);
            y += gap;
            gap *= 1.12f;
        }

        // 扫描线：一条亮带自上而下循环
        float scanY = (phase % 1f) * (h + 200) - 100;
        canvas.drawRect(0, scanY, w, scanY + 3, scanPaint);
        scanPaint.setColor(0x08FFFFFF);
        canvas.drawRect(0, scanY - 40, w, scanY, scanPaint);
        scanPaint.setColor(0x1FFFFFFF);

        // 星点（固定位置，闪烁靠 phase）
        float alpha = 0.35f + 0.35f * (float) Math.sin(phase * Math.PI * 6);
        starPaint.setAlpha((int) (alpha * 255));
        for (int i = 0; i < 26; i++) {
            float sx = ((i * 97) % w) + (i % 3) * 6f;
            float sy = ((i * 173) % h);
            canvas.drawCircle(sx, sy, (i % 4 == 0) ? 2.4f : 1.4f, starPaint);
        }

        phase += 0.006f;
        if (phase > 1f) {
            phase -= 1f;
        }
        postInvalidateDelayed(24);
    }
}
