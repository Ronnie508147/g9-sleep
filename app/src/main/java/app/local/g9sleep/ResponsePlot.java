package app.local.g9sleep;

import android.graphics.*;
import android.view.View;

final class ResponsePlot extends View {
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final LightActivity a;
  private int[] range;

  private final Path path = new Path();
  private LinearGradient stroke, fill;

  ResponsePlot(android.content.Context context) {
    super(context);
    this.a = (LightActivity) context;
    setBackground(a.shape(0xff111421, 14));
  }

  @Override
  protected void onSizeChanged(int w, int h, int ow, int oh) {
    stroke =
        new LinearGradient(a.dp(20), 0, w - a.dp(20), 0, a.mint, a.green, Shader.TileMode.CLAMP);
    fill =
        new LinearGradient(
            0, a.dp(22), 0, h - a.dp(27), 0x403fdfc3, 0x0b9080e6, Shader.TileMode.CLAMP);
  }

  void set(int[] value) {
    range = value;
    invalidate();
  }

  @Override
  protected void onDraw(Canvas c) {
    if (range == null) return;
    float l = a.dp(20), r = getWidth() - l, top = a.dp(22), bottom = getHeight() - a.dp(27);
    float w = r - l, h = bottom - top;
    p.setColor(0xff33374d);
    p.setStrokeWidth(a.dp(1));
    for (int n = 0; n <= 4; n++) {
      c.drawLine(l + w * n / 4, top, l + w * n / 4, bottom, p);
      c.drawLine(l, top + h * n / 4, r, top + h * n / 4, p);
    }
    p.setColor(a.muted);
    p.setTextSize(a.dp(11));
    p.setTextAlign(Paint.Align.LEFT);
    c.drawText("输出", l, top - a.dp(6), p);
    c.drawText("0", l, bottom + a.dp(17), p);
    p.setTextAlign(Paint.Align.RIGHT);
    c.drawText("输入 100%", r, bottom + a.dp(17), p);
    if (range[0] >= range[1]) return;
    float x = l + w * range[0] / 100f, y = l + w * range[1] / 100f;
    path.rewind();
    path.moveTo(l, bottom);
    path.lineTo(x, bottom);
    path.lineTo(y, top);
    path.lineTo(r, top);
    p.setStrokeWidth(a.dp(3));
    p.setStrokeJoin(Paint.Join.ROUND);
    p.setStyle(Paint.Style.STROKE);
    p.setShader(stroke);
    c.drawPath(path, p);
    path.lineTo(r, bottom);
    path.close();
    p.setShader(fill);
    p.setStyle(Paint.Style.FILL);
    c.drawPath(path, p);
    p.setShader(null);
    p.setColor(a.mint);
    c.drawCircle(x, bottom, a.dp(5), p);
    p.setColor(a.green);
    c.drawCircle(y, top, a.dp(5), p);
  }
}
