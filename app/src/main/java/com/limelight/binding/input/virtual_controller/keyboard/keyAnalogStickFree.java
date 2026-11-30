package com.limelight.binding.input.virtual_controller.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class keyAnalogStickFree extends keyBoardVirtualControllerElement {

    public final static long timeoutDoubleClick = 350;
    public final static long timeoutDeadzone = 150;

    private float radius_complete = 0;
    private float radius_analog_stick = 0;
    private float radius_dead_zone = 0;

    private final FreeStickPosition position = new FreeStickPosition();
    private boolean maximumDeflection;

    private float position_stick_x = 0;
    private float position_stick_y = 0;

    private boolean bIsFingerOnScreen = false;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private STICK_STATE stick_state = STICK_STATE.NO_MOVEMENT;

    private List<AnalogStickListener> listeners = new ArrayList<>();
    private long timeLastClick = -1;

    private int touchID = -1;
    private float touchStartX;
    private float touchStartY;

    protected String strStickSide = "摇杆";
    protected String[] textTipValues = {"▲", "◀", "▼", "▶"};

    private enum STICK_STATE { NO_MOVEMENT, MOVED_IN_DEAD_ZONE, MOVED_ACTIVE }

    public interface AnalogStickListener {
        void onMovement(float x, float y);
        void onClick();
        void onDoubleClick();
        void onRevoke();
    }

    public keyAnalogStickFree(KeyBoardController controller, Context context, String elementId) {
        super(controller, context, elementId);
        paint.setSubpixelText(true);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        // 严格遵循原版比例计算
        radius_complete = (getCorrectWidth() / 2f) * 0.6f - (2 * getDefaultStrokeWidth());
        radius_dead_zone = (getCorrectWidth() / 2f) * 0.3f;
        radius_analog_stick = (getCorrectWidth() / 2f) * 0.2f;
        super.onSizeChanged(w, h, oldw, oldh);
    }

    protected void setMaximumDeflection(boolean maximumDeflection) {
        this.maximumDeflection = maximumDeflection;
    }

    //未触摸状态是否绘制
    private boolean isDrawNormal=true;

    public keyAnalogStickFree setDrawNormal(boolean drawNormal) {
        isDrawNormal = drawNormal;
        return this;
    }

    @Override
    protected void onElementDraw(Canvas canvas) {
        canvas.drawColor(Color.TRANSPARENT);

        // 1. 编辑模式
        if (virtualController.getControllerMode() != KeyBoardController.ControllerMode.Active) {
            drawEditMode(canvas);
            return;
        }

        if(!bIsFingerOnScreen&&!isDrawNormal){
            return;
        }
        // 2. 确定绘制中心 (未按下时在控件中心，按下时在起点)
        float cX = bIsFingerOnScreen ? touchStartX : getWidth() / 2f;
        float cY = bIsFingerOnScreen ? touchStartY : getHeight() / 2f;

        // 3. 绘制外圆和背景
        if(isDrawNormal){
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(getDefaultStrokeWidth());
            paint.setColor(strokeColor);
            canvas.drawCircle(cX, cY, radius_complete, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(getDefaultColor());
            canvas.drawCircle(cX, cY, radius_complete, paint);
        }

        // 4. 绘制方向字符
        if(textTipValues.length>3){
            drawDirectionText(canvas, cX, cY);
        }

        // 5. 绘制摇杆球 (计算位置完全同步原版逻辑)
        float sX = bIsFingerOnScreen ? position_stick_x : cX;
        float sY = bIsFingerOnScreen ? position_stick_y : cY;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(isPressed() ? pressedColor : getDefaultColor());
        canvas.drawCircle(sX, sY, radius_analog_stick, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(strokeColor);
        paint.setStrokeWidth(getDefaultStrokeWidth());
        canvas.drawCircle(sX, sY, radius_analog_stick, paint);
    }

    private void drawEditMode(Canvas canvas) {
        paint.setColor(getDefaultColor());
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2);
        canvas.drawRoundRect(2, 2, getWidth() - 2, getHeight() - 2, 20, 20, paint);

        paint.setColor(textColor);
        paint.setTextSize(Math.min(getWidth(), getHeight()) / 6f);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        Paint.FontMetrics fm = paint.getFontMetrics();
        canvas.drawText(strStickSide, getWidth() / 2f, getHeight() / 2f + (fm.bottom - fm.top) / 4, paint);
    }

    private void drawDirectionText(Canvas canvas, float cX, float cY) {
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(radius_complete * 0.35f);
        paint.setColor(textColor);
        paint.setFakeBoldText(true);
        float offset = radius_complete * 0.72f;
        Paint.FontMetrics fm = paint.getFontMetrics();
        float fix = (fm.bottom - fm.top) / 2 - fm.bottom;
        canvas.drawText(textTipValues[0], cX, cY - offset + fix, paint);
        canvas.drawText(textTipValues[2], cX, cY + offset + fix, paint);
        canvas.drawText(textTipValues[1], cX - offset, cY + fix, paint);
        canvas.drawText(textTipValues[3], cX + offset, cY + fix, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (virtualController.getControllerMode() == KeyBoardController.ControllerMode.Active) {
            // This stick tracks pointer IDs itself. The base class's index-zero filter can
            // otherwise swallow the owning finger's POINTER_UP after pointer reordering.
            return onElementTouchEvent(event);
        }
        releaseTouch();
        return super.onTouchEvent(event);
    }

    @Override
    public boolean onElementTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int actionIndex = event.getActionIndex();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                releaseTouch();
                touchID = event.getPointerId(actionIndex);
                touchStartX = event.getX(actionIndex);
                touchStartY = event.getY(actionIndex);
                position_stick_x = touchStartX;
                position_stick_y = touchStartY;
                bIsFingerOnScreen = true;
                setPressed(true);

                stick_state = STICK_STATE.MOVED_IN_DEAD_ZONE;
                if (timeLastClick >= 0 && event.getEventTime() - timeLastClick <= timeoutDoubleClick) {
                    notifyOnDoubleClick();
                } else {
                    notifyOnClick();
                }
                timeLastClick = event.getEventTime();
                break;

            case MotionEvent.ACTION_MOVE:
                if (bIsFingerOnScreen) {
                    int pointerIndex = event.findPointerIndex(touchID);
                    if (pointerIndex >= 0) {
                        updatePositionInternal(event.getX(pointerIndex), event.getY(pointerIndex), event.getEventTime());
                    } else {
                        releaseTouch();
                    }
                }
                break;

            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(actionIndex) == touchID) {
                    releaseTouch();
                }
                break;

            case MotionEvent.ACTION_UP:
                releaseTouch();
                break;

            case MotionEvent.ACTION_CANCEL:
                // Cancellation applies to the whole gesture, regardless of actionIndex.
                releaseTouch();
                timeLastClick = -1;
                break;
        }
        invalidate();
        return true;
    }

    private void updatePositionInternal(float tx, float ty, long eventTime) {
        float complete = radius_complete - radius_analog_stick;
        float dx = tx - touchStartX;
        float dy = ty - touchStartY;
        position.update(dx, dy, complete, maximumDeflection);
        position_stick_x = touchStartX + position.offsetX;
        position_stick_y = touchStartY + position.offsetY;

        if (maximumDeflection) {
            stick_state = position.x != 0 || position.y != 0 ?
                    STICK_STATE.MOVED_ACTIVE : STICK_STATE.MOVED_IN_DEAD_ZONE;
            notifyOnMovement(position.x, position.y);
            return;
        }

        stick_state = (stick_state == STICK_STATE.MOVED_ACTIVE ||
                eventTime - timeLastClick > timeoutDeadzone ||
                Math.hypot(dx, dy) > radius_dead_zone) ?
                STICK_STATE.MOVED_ACTIVE : STICK_STATE.MOVED_IN_DEAD_ZONE;

        if (stick_state == STICK_STATE.MOVED_ACTIVE) {
            notifyOnMovement(position.x, position.y);
        }
    }

    private void releaseTouch() {
        if (!bIsFingerOnScreen) {
            return;
        }
        bIsFingerOnScreen = false;
        touchID = -1;
        setPressed(false);
        stick_state = STICK_STATE.NO_MOVEMENT;
        position_stick_x = touchStartX;
        position_stick_y = touchStartY;
        // Clear axes before releasing L3/R3 so no release packet repeats the old direction.
        notifyOnMovement(0, 0);
        notifyOnRevoke();
        invalidate();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) {
            releaseTouch();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        releaseTouch();
        super.onDetachedFromWindow();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) {
            releaseTouch();
        }
    }

    public keyAnalogStickFree setTextTipValues(String[] textTipValues) {
        this.textTipValues = textTipValues;
        return this;
    }

    public void addAnalogStickListener(AnalogStickListener l) { listeners.add(l); }
    private void notifyOnMovement(float x, float y) { for (AnalogStickListener l : listeners) l.onMovement(x, y); }
    private void notifyOnClick() { for (AnalogStickListener l : listeners) l.onClick(); }
    private void notifyOnDoubleClick() { for (AnalogStickListener l : listeners) l.onDoubleClick(); }
    private void notifyOnRevoke() { for (AnalogStickListener l : listeners) l.onRevoke(); }
}
