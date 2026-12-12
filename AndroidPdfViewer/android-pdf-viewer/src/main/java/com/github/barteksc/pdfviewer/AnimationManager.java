/**
 * Copyright 2016 Bartosz Schiller
 * <p/>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p/>
 * http://www.apache.org/licenses/LICENSE-2.0
 * <p/>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.github.barteksc.pdfviewer;

import android.animation.Animator;
import android.animation.Animator.AnimatorListener;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.animation.ValueAnimator.AnimatorUpdateListener;
import android.graphics.PointF;
import android.view.Choreographer;
import android.view.Display;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;


/**
 * This manager is used by the PDFView to launch animations.
 * It uses the ValueAnimator appeared in API 11 to start
 * an animation, and call moveTo() on the PDFView as a result
 * of each animation update.
 */
class AnimationManager {

    private enum AnimationKind { SCROLL, ZOOM }

    interface FrameScheduler {
        void post(Choreographer.FrameCallback callback);

        void remove(Choreographer.FrameCallback callback);

        long frameIntervalNanos();
    }

    private static final class ChoreographerFrames implements FrameScheduler {
        private static final float FALLBACK_REFRESH_RATE = 60f;

        private final View view;

        ChoreographerFrames(View view) {
            this.view = view;
        }

        @Override
        public long frameIntervalNanos() {
            Display display = view.getDisplay();
            float refreshRate = display != null ? display.getRefreshRate() : FALLBACK_REFRESH_RATE;
            if (!(refreshRate >= 1f)) {
                refreshRate = FALLBACK_REFRESH_RATE;
            }
            return (long) (1_000_000_000.0 / refreshRate);
        }

        @Override
        public void post(Choreographer.FrameCallback callback) {
            Choreographer.getInstance().postFrameCallback(callback);
        }

        @Override
        public void remove(Choreographer.FrameCallback callback) {
            Choreographer.getInstance().removeFrameCallback(callback);
        }
    }

    private PDFView pdfView;

    private ValueAnimator animation;

    private AnimationKind animationKind;

    private final FrameScheduler frames;

    private final FlingCurve flingX;

    private final FlingCurve flingY;

    private final Choreographer.FrameCallback flingFrame = this::onFlingFrame;

    private long flingStartNanos = -1L;

    private boolean flinging = false;

    private boolean pageFlinging = false;

    public AnimationManager(PDFView pdfView) {
        this(pdfView, new ChoreographerFrames(pdfView),
                pdfView.getResources().getDisplayMetrics().density, ViewConfiguration.getScrollFriction());
    }

    AnimationManager(PDFView pdfView, FrameScheduler frames, float density, float friction) {
        this.pdfView = pdfView;
        this.frames = frames;
        flingX = new FlingCurve(density, friction);
        flingY = new FlingCurve(density, friction);
    }

    public void startXAnimation(float xFrom, float xTo) {
        stopAll();
        animationKind = AnimationKind.SCROLL;
        xTo = pdfView.pixelAlignedOffsetX(xTo, pdfView.getCurrentYOffset());
        animation = ValueAnimator.ofFloat(xFrom, xTo);
        XAnimation xAnimation = new XAnimation();
        animation.setInterpolator(new DecelerateInterpolator());
        animation.addUpdateListener(xAnimation);
        animation.addListener(xAnimation);
        animation.setDuration(400);
        animation.start();
        pdfView.publishDebugState();
    }

    public void startYAnimation(float yFrom, float yTo) {
        stopAll();
        animationKind = AnimationKind.SCROLL;
        yTo = pdfView.pixelAlignedOffsetY(pdfView.getCurrentXOffset(), yTo);
        animation = ValueAnimator.ofFloat(yFrom, yTo);
        YAnimation yAnimation = new YAnimation();
        animation.setInterpolator(new DecelerateInterpolator());
        animation.addUpdateListener(yAnimation);
        animation.addListener(yAnimation);
        animation.setDuration(400);
        animation.start();
        pdfView.publishDebugState();
    }

    public void startZoomAnimation(float centerX, float centerY, float zoomFrom, float zoomTo) {
        startZoomAnimation(centerX, centerY, zoomFrom, zoomTo, null);
    }

    public void startZoomAnimation(float centerX, float centerY, float zoomFrom, float zoomTo, PointF endOffsets) {
        stopAll();
        animationKind = AnimationKind.ZOOM;
        animation = ValueAnimator.ofFloat(zoomFrom, zoomTo);
        animation.setInterpolator(new DecelerateInterpolator());
        ZoomAnimation zoomAnim = new ZoomAnimation(centerX, centerY, zoomTo, endOffsets);
        animation.addUpdateListener(zoomAnim);
        animation.addListener(zoomAnim);
        animation.setDuration(400);
        animation.start();
        pdfView.publishDebugState();
    }

    public void startFlingAnimation(float startX, float startY, float velocityX, float velocityY,
                                    float minX, float maxX, float minY, float maxY) {
        stopAll();
        flingX.start(startX, velocityX, minX, maxX);
        flingY.start(startY, velocityY, minY, maxY);
        float endX = flingX.end();
        float endY = flingY.end();
        flingX.endAt(pdfView.pixelAlignedOffsetX(endX, endY));
        flingY.endAt(pdfView.pixelAlignedOffsetY(endX, endY));
        flingStartNanos = -1L;
        flinging = true;
        notifyFlingState();
        frames.post(flingFrame);
        pdfView.publishDebugState();
    }

    public void startPageFlingAnimation(float targetOffset) {
        if (pdfView.isSwipeVertical()) {
            startYAnimation(pdfView.getCurrentYOffset(), targetOffset);
        } else {
            startXAnimation(pdfView.getCurrentXOffset(), targetOffset);
        }
        pageFlinging = true;
        notifyFlingState();
        pdfView.publishDebugState();
    }

    void onFlingFrame(long frameTimeNanos) {
        if (!flinging) {
            return;
        }
        if (flingStartNanos < 0L) {
            flingStartNanos = frameTimeNanos - frames.frameIntervalNanos();
        }
        long elapsed = frameTimeNanos - flingStartNanos;
        float y = flingY.positionAt(elapsed);
        pdfView.moveTo(flingX.positionAt(elapsed), y);
        pdfView.loadPageByOffset();
        if (!flingX.isFinishedAt(elapsed) || !flingY.isFinishedAt(elapsed)) {
            frames.post(flingFrame);
            return;
        }
        flinging = false;
        notifyFlingState();
        pdfView.loadPages();
        hideHandle();
        pdfView.performPageSnap();
        pdfView.publishDebugState();
    }

    public void stopAll() {
        if (animation != null) {
            animation.cancel();
            animation = null;
        }
        stopFling();
    }

    public void stopScrollAnimation() {
        if (animation != null && animationKind == AnimationKind.SCROLL) {
            animation.cancel();
            animation = null;
        }
    }

    public void stopFling() {
        flinging = false;
        notifyFlingState();
        frames.remove(flingFrame);
    }

    public boolean isFlinging() {
        return flinging || pageFlinging;
    }

    boolean isAnimating() {
        return (animation != null && animation.isRunning()) || flinging;
    }

    private void notifyFlingState() {
        pdfView.setRenderFlinging(isFlinging());
    }

    class XAnimation extends AnimatorListenerAdapter implements AnimatorUpdateListener {

        @Override
        public void onAnimationUpdate(ValueAnimator animation) {
            float offset = (Float) animation.getAnimatedValue();
            pdfView.moveTo(offset, pdfView.getCurrentYOffset());
            pdfView.loadPageByOffset();
        }

        @Override
        public void onAnimationCancel(Animator animation) {
            pdfView.loadPages();
            pageFlinging = false;
            notifyFlingState();
            hideHandle();
            pdfView.publishDebugState();
        }

        @Override
        public void onAnimationEnd(Animator animation) {
            pdfView.loadPages();
            pageFlinging = false;
            notifyFlingState();
            hideHandle();
            pdfView.publishDebugState();
        }
    }

    class YAnimation extends AnimatorListenerAdapter implements AnimatorUpdateListener {

        @Override
        public void onAnimationUpdate(ValueAnimator animation) {
            float offset = (Float) animation.getAnimatedValue();
            pdfView.moveTo(pdfView.getCurrentXOffset(), offset);
            pdfView.loadPageByOffset();
        }

        @Override
        public void onAnimationCancel(Animator animation) {
            pdfView.loadPages();
            pageFlinging = false;
            notifyFlingState();
            hideHandle();
            pdfView.publishDebugState();
        }

        @Override
        public void onAnimationEnd(Animator animation) {
            pdfView.loadPages();
            pageFlinging = false;
            notifyFlingState();
            hideHandle();
            pdfView.publishDebugState();
        }
    }

    class ZoomAnimation implements AnimatorUpdateListener, AnimatorListener {

        private final float centerX;
        private final float centerY;
        private final float targetZoom;
        private final PointF endOffsets;
        private boolean cancelled;

        public ZoomAnimation(float centerX, float centerY, float targetZoom, PointF endOffsets) {
            this.centerX = centerX;
            this.centerY = centerY;
            this.targetZoom = targetZoom;
            this.endOffsets = endOffsets;
        }

        @Override
        public void onAnimationUpdate(ValueAnimator animation) {
            float zoom = (Float) animation.getAnimatedValue();
            pdfView.zoomCenteredTo(zoom, new PointF(centerX, centerY));
        }

        @Override
        public void onAnimationCancel(Animator animation) {
            cancelled = true;
            pdfView.loadPages();
            hideHandle();
            pdfView.publishDebugState();
        }

        @Override
        public void onAnimationEnd(Animator animation) {
            if (endOffsets != null) {
                pdfView.zoomTo(targetZoom);
                pdfView.moveTo(pdfView.pixelAlignedOffsetX(endOffsets.x, endOffsets.y),
                        pdfView.pixelAlignedOffsetY(endOffsets.x, endOffsets.y));
                pdfView.loadPages();
            } else {
                pdfView.loadPages();
                if (!cancelled) {
                    pdfView.performPageSnap();
                }
            }
            hideHandle();
            pdfView.publishDebugState();
        }

        @Override
        public void onAnimationRepeat(Animator animation) {
        }

        @Override
        public void onAnimationStart(Animator animation) {
        }

    }

    private void hideHandle() {
        if (pdfView.getScrollHandle() != null) {
            pdfView.getScrollHandle().hideDelayed();
        }
    }

}
