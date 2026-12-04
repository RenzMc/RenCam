package com.renzmc.rencam.gallery;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.appcompat.app.AppCompatActivity;

import com.renzmc.rencam.R;
import com.renzmc.rencam.livephoto.LivePhotoHelper;

import java.io.File;
import java.io.InputStream;

/**
 * Full-screen viewer for the RenCam in-app gallery.
 *
 * <p>Supports three playback modes via a Static / Play / Loop segmented control:</p>
 * <ul>
 *   <li><b>Static</b> &ndash; show only the still frame (for a video, show a poster frame).</li>
 *   <li><b>Play</b> &ndash; play the Live Photo motion / video once, then return to the still.</li>
 *   <li><b>Loop</b> &ndash; continuously loop the Live Photo motion / video.</li>
 * </ul>
 *
 * <p>Live Photo motion is extracted once from the embedded MP4 and cached on the
 * {@link GalleryItem}, so switching modes doesn't re-extract every time.</p>
 *
 * @author RenzMc
 */
public class LivePhotoViewerActivity extends AppCompatActivity {
    private static final String TAG = "LivePhotoViewer";

    public static final String EXTRA_POSITION = "position";

    private static final int MODE_STATIC = 0;
    private static final int MODE_PLAY = 1;
    private static final int MODE_LOOP = 2;

    private ImageView imageView;
    private VideoView videoView;
    private ProgressBar progress;
    private ImageView playHint;
    private TextView liveBadge;
    private TextView counter;
    private ImageButton prevButton;
    private ImageButton nextButton;
    private View modesBar;
    private TextView modeStatic;
    private TextView modePlay;
    private TextView modeLoop;

    private int position;
    private int mode = MODE_PLAY;
    private boolean isPlaying = false;
    private boolean currentIsMotion = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private GestureDetector gestureDetector;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live_photo_viewer);

        imageView = findViewById(R.id.viewer_image);
        videoView = findViewById(R.id.viewer_video);
        progress = findViewById(R.id.viewer_progress);
        playHint = findViewById(R.id.viewer_play);
        liveBadge = findViewById(R.id.viewer_live_badge);
        counter = findViewById(R.id.viewer_counter);
        prevButton = findViewById(R.id.viewer_prev);
        nextButton = findViewById(R.id.viewer_next);
        modesBar = findViewById(R.id.viewer_modes);
        modeStatic = findViewById(R.id.viewer_mode_static);
        modePlay = findViewById(R.id.viewer_mode_play);
        modeLoop = findViewById(R.id.viewer_mode_loop);

        position = getIntent().getIntExtra(EXTRA_POSITION, 0);

        findViewById(R.id.viewer_close).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        prevButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                move(-1);
            }
        });
        nextButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                move(1);
            }
        });

        modeStatic.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setMode(MODE_STATIC);
            }
        });
        modePlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setMode(MODE_PLAY);
            }
        });
        modeLoop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setMode(MODE_LOOP);
            }
        });

        // Tap the media to play / pause, swipe left-right to navigate.
        View.OnClickListener tapListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onMediaTapped();
            }
        };
        imageView.setOnClickListener(tapListener);
        playHint.setOnClickListener(tapListener);
        videoView.setOnClickListener(tapListener);

        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null) {
                    return false;
                }
                float dx = e2.getX() - e1.getX();
                float dy = e2.getY() - e1.getY();
                if (Math.abs(dx) > Math.abs(dy) && Math.abs(dx) > 80) {
                    move(dx < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }
        });
        // Feed touches on the media to the gesture detector without swallowing taps, so both
        // "tap to play" and "swipe to navigate" work.
        View.OnTouchListener swipeForwarder = new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                gestureDetector.onTouchEvent(event);
                return false;
            }
        };
        imageView.setOnTouchListener(swipeForwarder);
        videoView.setOnTouchListener(swipeForwarder);

        updateModeUI();
        show();
    }

    private GalleryItem currentItem() {
        if (position < 0 || position >= GalleryActivity.currentItems.size()) {
            return null;
        }
        return GalleryActivity.currentItems.get(position);
    }

    private void move(int delta) {
        int np = position + delta;
        if (np < 0 || np >= GalleryActivity.currentItems.size()) {
            return;
        }
        position = np;
        show();
    }

    private void setMode(int newMode) {
        if (mode == newMode) {
            return;
        }
        mode = newMode;
        updateModeUI();
        applyMode();
    }

    private void updateModeUI() {
        styleSegment(modeStatic, mode == MODE_STATIC);
        styleSegment(modePlay, mode == MODE_PLAY);
        styleSegment(modeLoop, mode == MODE_LOOP);
    }

    private void styleSegment(TextView view, boolean selected) {
        if (view == null) {
            return;
        }
        view.setBackgroundResource(selected ? R.drawable.bg_segment_selected : R.drawable.bg_segment_normal);
        view.setTextColor(selected ? 0xFF000000 : 0xFFFFFFFF);
    }

    private void show() {
        final GalleryItem item = currentItem();
        if (item == null) {
            finish();
            return;
        }
        stopPlayback();
        imageView.setVisibility(View.VISIBLE);
        imageView.setImageBitmap(null);
        progress.setVisibility(View.VISIBLE);
        playHint.setVisibility(View.GONE);
        liveBadge.setVisibility(View.GONE);
        currentIsMotion = false;

        prevButton.setEnabled(position > 0);
        nextButton.setEnabled(position < GalleryActivity.currentItems.size() - 1);
        counter.setText(getString(R.string.gallery_counter, position + 1, GalleryActivity.currentItems.size()));

        // Hide the mode switcher until we know whether this item is playable.
        modesBar.setVisibility(View.GONE);

        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean isMotion = item.isVideo ? false
                        : (item.motionPhotoChecked ? item.isMotionPhoto
                        : LivePhotoHelper.isMotionPhoto(LivePhotoViewerActivity.this, item.uri));
                final Bitmap bmp = item.isVideo ? decodeVideoPoster(item.uri) : decodeStill(item.uri);
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            return;
                        }
                        progress.setVisibility(View.GONE);
                        currentIsMotion = isMotion;
                        if (bmp != null) {
                            imageView.setImageBitmap(bmp);
                        }
                        if (isMotion) {
                            liveBadge.setVisibility(View.VISIBLE);
                        }
                        // Hide the switcher for plain photos.
                        boolean playable = item.isVideo || isMotion;
                        modesBar.setVisibility(playable ? View.VISIBLE : View.GONE);
                        applyMode();
                    }
                });
            }
        }, "ViewerLoad").start();
    }

    /** Applies the current mode to the item that's already loaded. */
    private void applyMode() {
        final GalleryItem item = currentItem();
        if (item == null) {
            return;
        }
        boolean playable = item.isVideo || currentIsMotion;
        if (!playable) {
            stopPlayback();
            imageView.setVisibility(View.VISIBLE);
            playHint.setVisibility(View.GONE);
            return;
        }

        if (mode == MODE_STATIC) {
            stopPlayback();
            imageView.setVisibility(View.VISIBLE);
            playHint.setVisibility(View.VISIBLE);
            return;
        }

        if (mode == MODE_LOOP) {
            playHint.setVisibility(View.GONE);
            startPlayback(true);
            return;
        }

        // MODE_PLAY
        if (item.isVideo) {
            // Videos auto-play once when opened in Play mode.
            playHint.setVisibility(View.GONE);
            startPlayback(false);
        } else {
            // Live Photo: show the still with a play hint; tapping plays the motion once.
            stopPlayback();
            imageView.setVisibility(View.VISIBLE);
            playHint.setVisibility(View.VISIBLE);
        }
    }

    private void onMediaTapped() {
        final GalleryItem item = currentItem();
        if (item == null) {
            return;
        }
        boolean playable = item.isVideo || currentIsMotion;
        if (!playable) {
            return;
        }
        if (isPlaying) {
            stopPlayback();
            imageView.setVisibility(View.VISIBLE);
            playHint.setVisibility(View.VISIBLE);
            return;
        }
        // Play once from a tap (regardless of Static/Play), loop only if Loop is selected.
        startPlayback(mode == MODE_LOOP);
    }

    private void startPlayback(final boolean loop) {
        final GalleryItem item = currentItem();
        if (item == null) {
            return;
        }
        if (item.isVideo) {
            playVideo(item.uri, loop);
            return;
        }
        // Live Photo: reuse the cached extraction if we have it.
        File cached = item.liveVideoFile;
        if (cached != null && cached.exists()) {
            playVideo(Uri.fromFile(cached), loop);
            return;
        }
        progress.setVisibility(View.VISIBLE);
        playHint.setVisibility(View.GONE);
        new Thread(new Runnable() {
            @Override
            public void run() {
                File out = new File(getCacheDir(), "viewer_live_" + System.currentTimeMillis() + ".mp4");
                final boolean ok = LivePhotoHelper.extractVideoFromMotionPhoto(
                        LivePhotoViewerActivity.this, item.uri, out);
                if (ok) {
                    item.liveVideoFile = out;
                }
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) {
                            return;
                        }
                        progress.setVisibility(View.GONE);
                        if (ok) {
                            playVideo(Uri.fromFile(out), loop);
                        } else {
                            playHint.setVisibility(View.VISIBLE);
                        }
                    }
                });
            }
        }, "ViewerExtract").start();
    }

    private void playVideo(Uri uri, final boolean loop) {
        imageView.setVisibility(View.GONE);
        playHint.setVisibility(View.GONE);
        videoView.setVisibility(View.VISIBLE);
        // RenCam: set the listeners BEFORE setVideoURI(). setVideoURI() kicks off prepareAsync(),
        // and for a small local file that can finish before a listener registered afterwards is
        // attached - in which case onPrepared() never fires and the clip never starts (the "Live
        // Photo won't play" symptom). Registering first removes that race.
        videoView.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                mp.setLooping(loop);
                isPlaying = true;
                videoView.start();
            }
        });
        videoView.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                isPlaying = false;
                GalleryItem item = currentItem();
                if (item != null && !item.isVideo) {
                    // Live Photo: return to the still after the motion plays once.
                    stopPlayback();
                    imageView.setVisibility(View.VISIBLE);
                    playHint.setVisibility(View.VISIBLE);
                }
            }
        });
        videoView.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                isPlaying = false;
                stopPlayback();
                imageView.setVisibility(View.VISIBLE);
                GalleryItem item = currentItem();
                if (item != null && !item.isVideo) {
                    playHint.setVisibility(View.VISIBLE);
                }
                return true;
            }
        });
        // Now that every listener is attached, start preparing the clip.
        videoView.setVideoURI(uri);
    }

    private void stopPlayback() {
        isPlaying = false;
        try {
            if (videoView.isPlaying()) {
                videoView.stopPlayback();
            }
        } catch (Exception ignored) {
        }
        videoView.setVisibility(View.GONE);
    }

    private Bitmap decodeStill(Uri uri) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(is, null, bounds);
            }
            int sample = 1;
            int w = bounds.outWidth;
            int h = bounds.outHeight;
            while (w / (sample * 2) >= 1080 && h / (sample * 2) >= 1080) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                return BitmapFactory.decodeStream(is, null, opts);
            }
        } catch (Exception e) {
            Log.e(TAG, "decodeStill failed", e);
            return null;
        }
    }

    private Bitmap decodeVideoPoster(Uri uri) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            return retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
        } catch (Exception e) {
            Log.e(TAG, "decodeVideoPoster failed", e);
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopPlayback();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopPlayback();
    }
}
