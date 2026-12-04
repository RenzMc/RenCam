package com.renzmc.rencam.gallery;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.FrameLayout;

/**
 * A {@link FrameLayout} that always measures itself as a perfect square (height == width).
 *
 * <p>Used as the root of {@code gallery_item.xml} so every cell in the in-app gallery grid is a
 * crisp square, like the iOS Photos grid. Without this, a {@code match_parent} height inside a
 * {@link android.widget.GridView} can be measured against the full list height and blow each row
 * up to a full screen.</p>
 *
 * @author RenzMc
 */
public class SquareFrameLayout extends FrameLayout {

    public SquareFrameLayout(Context context) {
        super(context);
    }

    public SquareFrameLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public SquareFrameLayout(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // Measure width normally, then force the height to match the width.
        super.onMeasure(widthMeasureSpec, widthMeasureSpec);
        int size = getMeasuredWidth();
        setMeasuredDimension(size, size);
    }
}
