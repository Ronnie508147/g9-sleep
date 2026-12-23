package app.local.g9sleep;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Random;

/** Scalable, original controller and night landscape shared by the header and guide. */
final class NightScene extends View {
  private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final boolean banner;
  private int page;
  private Picture frame;
  private boolean custom;
  private int leftColor, rightColor, homeColor;

  void colors(int l, int r, int h) {
    if (custom && l == leftColor && r == rightColor && h == homeColor) return;
    custom = true;
    leftColor = l;
    rightColor = r;
    homeColor = h;
    rebuild();
    invalidate();
  }

  public NightScene(Context context) {
    this(context, true);
  }

  private void rebuild() {
    if (getWidth() <= 0 || getHeight() <= 0) return;
    frame = new Picture();
    Canvas canvas = frame.beginRecording(getWidth(), getHeight());
    paintScene(canvas);
    frame.endRecording();
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldW, int oldH) {
    rebuild();
  }

  NightScene(Context context, boolean banner) {
    super(context);
    this.banner = banner;
  }

  void page(int value) {
    page = value;
    rebuild();
    invalidate();
  }

  private Paint solid(int c) {
    ink.setStyle(Paint.Style.FILL);
    ink.setShader(null);
    ink.setColor(c);
    return ink;
  }

  private Paint line(int c, float width) {
    solid(c);
    ink.setStyle(Paint.Style.STROKE);
    ink.setStrokeWidth(width);
    ink.setStrokeCap(Paint.Cap.ROUND);
    return ink;
  }

  private Paint wash(float y, float end, int... colors) {
    solid(Color.WHITE);
    ink.setShader(new LinearGradient(0, y, 0, end, colors, null, Shader.TileMode.CLAMP));
    return ink;
  }

  private void glow(Canvas c, float x, float y, float size, int color) {
    solid(Color.WHITE);
    ink.setShader(new RadialGradient(x, y, size, color, color & 0xffffff, Shader.TileMode.CLAMP));
    c.drawCircle(x, y, size, ink);
  }

  private void star(Canvas c, float x, float y, float r) {
    Path s = new Path();
    s.moveTo(x, y - r);
    s.quadTo(x, y, x + r * .72f, y);
    s.quadTo(x, y, x, y + r);
    s.quadTo(x, y, x - r * .72f, y);
    s.quadTo(x, y, x, y - r);
    c.drawPath(s, solid(0xfff9e4ff));
  }

  private void moon(Canvas c, float x, float y, float r) {
    glow(c, x, y, r * 2.8f, 0x64ffe5da);
    Path a = new Path(), b = new Path();
    a.addCircle(x, y, r, Path.Direction.CW);
    b.addCircle(x + r * .42f, y - r * .38f, r * .93f, Path.Direction.CW);
    a.op(b, Path.Op.DIFFERENCE);
    c.drawPath(a, solid(0xffffebc8));
  }

  private void sky(Canvas c, float w) {
    c.drawRect(0, 0, w, 160, wash(0, 160, 0xff24234a, 0xff524592, 0xffae85e2));
    glow(c, w * .72f, 122, 198, 0xbba897ff);
    Random rand = new Random(314);
    for (int i = 0; i < w * .29f; i++) {
      float x = rand.nextFloat() * w, y = rand.nextFloat() * 120;
      if (i % 24 == 0) star(c, x, y, 3 + rand.nextFloat() * 3);
      else c.drawCircle(x, y, rand.nextFloat() * .9f + .32f, solid(0xaadcd9fe));
    }
    for (int i = 0; i < 3; i++) {
      float x = w * (i == 0 ? .45f : i == 1 ? .92f : .56f), y = i == 0 ? 56 : i == 1 ? 37 : 21;
      solid(Color.WHITE);
      ink.setShader(
          new LinearGradient(x, y, x + 60, y - 24, 0xffd0c8ff, 0x00d0c8ff, Shader.TileMode.CLAMP));
      Path meteor = new Path();
      meteor.moveTo(x, y);
      meteor.lineTo(x + 60, y - 24);
      meteor.lineTo(x + 1, y + 1.8f);
      c.drawPath(meteor, ink);
    }
    for (int i = 0; i < 3; i++) {
      Path mountain = new Path();
      mountain.moveTo(0, 160);
      for (float x = 0; x <= w + 20; x += 12) {
        double t = x * .027 + i * 2.84;
        float y =
            (float)
                (107
                    + i * 17
                    + 13 * Math.sin(t * .5)
                    + 5 * Math.sin(t * 2)
                    + 4 * rand.nextDouble());
        mountain.lineTo(x, y);
        if (i == 2 && rand.nextBoolean()) {
          float h = 5 + rand.nextFloat() * 13;
          for (int j = 0; j < 3; j++) {
            float s = h * (1 - j * .21f);
            Path pine = new Path();
            pine.moveTo(x, y - h);
            pine.lineTo(x - s * .23f, y - h + s);
            pine.lineTo(x + s * .23f, y - h + s);
            c.drawPath(pine, solid(0xff25234c));
          }
        }
      }
      mountain.lineTo(w, 160);
      mountain.close();
      c.drawPath(mountain, solid(new int[] {0xff6256a4, 0xff423978, 0xff25234c}[i]));
    }
  }

  private void screen(Canvas c) {
    c.save();
    Path area = new Path();
    area.addRoundRect(new RectF(-104, -51, 104, 51), 5, 5, Path.Direction.CW);
    c.clipPath(area);
    c.drawRect(-104, -51, 104, 51, wash(-51, 34, 0xff332b88, 0xff7666da, 0xffdb9cee, 0xffffcc9b));
    glow(c, 20, -8, 68, 0x91ffc5a3);
    Random r = new Random(122);
    for (int i = 0; i < 70; i++)
      c.drawCircle(
          r.nextFloat() * 208 - 104,
          r.nextFloat() * 42 - 52,
          r.nextFloat() * .7f + .16f,
          solid(0xcaffffff));
    moon(c, 17, -22, 14);
    star(c, 32, -36, 3.1f);
    star(c, -38, -24, 2.4f);
    star(c, 59, -13, 3.6f);
    for (int j = 0; j < 3; j++) {
      Path range = new Path();
      range.moveTo(-108, 53);
      for (int x = -108; x <= 110; x += 6) {
        float y =
            16
                + j * 12
                - Math.abs(x - 8) * .20f
                - (float) Math.sin(x * .083f + j * 3.5f) * 6
                - r.nextFloat() * 5;
        range.lineTo(x, y);
      }
      range.lineTo(110, 56);
      range.close();
      c.drawPath(range, solid(new int[] {0xff8c63bc, 0xff574596, 0xff2c2962}[j]));
    }
    Path lake = new Path();
    lake.moveTo(-33, 27);
    lake.lineTo(70, 27);
    lake.lineTo(-9, 34);
    lake.lineTo(49, 38);
    lake.lineTo(-4, 54);
    lake.lineTo(-40, 54);
    lake.lineTo(18, 39);
    lake.lineTo(-32, 34);
    lake.lineTo(34, 29);
    lake.close();
    c.drawPath(lake, wash(27, 51, 0xffffc8b3, 0xff9379ec));
    for (int i = 0; i < 80; i++) {
      float x = r.nextFloat() * 212 - 106,
          y = 58 - Math.abs(x) * .18f,
          h = 4 + r.nextFloat() * Math.max(0, Math.abs(x) - 37) * .58f;
      for (int k = 0; k < 3; k++) {
        float t = y - h + k * h * .22f, b = t + h * .54f, dx = h * (.11f + k * .03f);
        Path pine = new Path();
        pine.moveTo(x, t);
        pine.lineTo(x - dx, b);
        pine.lineTo(x + dx, b);
        c.drawPath(pine, solid(0xff19183f));
      }
    }
    c.restore();
  }

  private void stick(Canvas c, float x, float y) {
    c.drawCircle(x, y, 14, solid(0xff0a0916));
    c.drawCircle(x, y - 1, 12, line(custom ? 0xff787593 : 0xff9f86ff, 1.4f));
    c.drawCircle(x, y - 1, 10, wash(y - 12, y + 9, 0xff6d6988, 0xff151424));
    c.drawCircle(x, y - 2, 7.4f, solid(0xff232236));
    c.drawCircle(x, y - 2, 7.3f, line(0xff11111d, .8f));
  }

  private void pad(Canvas c) {
    c.drawRoundRect(-116, -58, 116, 58, 11, 11, wash(-58, 58, 0xffaba3dd, 0xff514e77, 0xff837ba2));
    c.drawRoundRect(-114, -56.5f, 114, 56.5f, 10, 10, solid(0xff0a0a17));
    screen(c);
    for (int sign : new int[] {-1, 1}) {
      c.save();
      c.scale(sign, 1);
      c.drawRoundRect(120, -57, 152, -37, 7, 7, solid(0xff171427));
      Path p = new Path();
      p.moveTo(110, -53);
      p.lineTo(139, -53);
      p.cubicTo(160, -53, 163, -29, 165, 1);
      p.lineTo(167, 38);
      p.cubicTo(168, 62, 155, 65, 143, 56);
      p.lineTo(131, 46);
      p.lineTo(110, 46);
      p.close();
      c.drawPath(p, wash(-53, 60, 0xff6a678d, 0xff302d4a, 0xff19192c));
      c.drawPath(p, line(0xffa09ac8, 1.25f));
      c.drawLine(113, -50, 113, 43, line(0xff100f1e, 3));
      int strip = sign < 0 ? leftColor : rightColor;
      if (custom && strip != 0) {
        for (int j = 5; j >= 1; j--)
          c.drawLine(155, -31, 160, 36, line((strip & 0xffffff) | 0x22000000, 3 + j * 2));
      }
      c.drawLine(
          155,
          -31,
          160,
          36,
          line(custom ? (strip == 0 ? 0xff3b3856 : strip) : 0xff9380ff, custom ? 3 : 1.6f));
      c.drawRoundRect(120, -44, 129, -40, 2, 2, solid(0xff131423));
      if (sign < 0) {
        stick(c, 137, -21);
        c.drawRoundRect(118, 10, 142, 18, 2, 2, solid(0xff090a16));
        c.drawRoundRect(126, 2, 134, 26, 2, 2, solid(0xff090a16));
        c.drawCircle(130, 14, 3, solid(0xff1d1c32));
      } else {
        stick(c, 129, 17);
        for (int i = 0; i < 4; i++) {
          float x = 137 + (float) Math.sin(i * Math.PI / 2) * 10,
              y = -21 + (float) Math.cos(i * Math.PI / 2) * 10;
          c.drawCircle(x, y, 5.6f, solid(0xff0b0b1c));
          c.drawCircle(
              x, y - 1, 3.7f, solid(new int[] {0xff78e9d0, 0xffff98b1, 0xffffd99b, 0xff8db4ff}[i]));
        }
        if (!custom || homeColor != 0)
          glow(c, 150, 34, 17, custom ? (homeColor & 0xffffff) | 0xbb000000 : 0xaba685ff);
        c.drawCircle(
            150,
            34,
            custom ? 5 : 4,
            solid(custom ? (homeColor == 0 ? 0xff131423 : homeColor) : 0xffd9c3ff));
      }
      c.restore();
    }
  }

  @Override
  protected void onDraw(Canvas c) {
    if (frame != null) c.drawPicture(frame);
  }

  private void paintScene(Canvas c) {
    float scale = getHeight() / 160f, w = getWidth() / scale;
    c.save();
    c.scale(scale, scale);
    Path bounds = new Path();
    bounds.addRoundRect(new RectF(0, 0, w, 160), 22, 22, Path.Direction.CW);
    c.clipPath(bounds);
    sky(c, w);
    if (banner) {
      solid(Color.WHITE);
      ink.setShader(
          new LinearGradient(0, 0, w * .66f, 0, 0xff22233f, 0x0022233f, Shader.TileMode.CLAMP));
      c.drawRect(0, 0, w, 160, ink);
    }
    c.translate(banner ? w * .744f : w * .5f, 80);
    float size = Math.min(1f, w / (banner ? 785 : 380));
    if (banner && w < 655) {
      if (w > 415) moon(c, w * .075f, -5, 36);
    } else if (!banner && page == 1) {
      glow(c, 0, 0, 79, 0xcab89bff);
      c.drawCircle(0, 0, 48, wash(-48, 48, 0xff595680, 0xff111024));
      c.drawCircle(0, 0, 44, line(0xffd5baff, 3));
      c.drawCircle(0, 0, 36, solid(0xff202139));
      c.drawCircle(0, 0, 13, solid(0xffffe8bc));
      for (int i = 0; i < 8; i++) {
        c.rotate(45);
        c.drawLine(0, 21, 0, 26, line(0xffffe8bc, 3));
      }
    } else if (!banner && page == 2) {
      moon(c, -3, 0, 48);
      star(c, 24, -33, 13);
      star(c, 46, 0, 8);
      star(c, -53, -42, 6);
    } else {
      c.scale(size, size);
      if (!custom) c.rotate(-4);
      pad(c);
    }
    c.restore();
  }
}
