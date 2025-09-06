package com.camera.filter.view;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.opengl.GLSurfaceView;
import android.util.AttributeSet;
import android.view.Surface;

import com.camera.filter.opengl.CameraRenderer;
import com.camera.filter.opengl.FilterType;

public class CameraGLSurfaceView extends GLSurfaceView {
    private static final String TAG = "CameraGLSurfaceView";
    
    private CameraRenderer renderer;
    private Surface cameraSurface;
    
    public interface OnSurfaceReadyListener {
        void onSurfaceReady(Surface surface);
    }
    
    private OnSurfaceReadyListener surfaceReadyListener;
    
    public CameraGLSurfaceView(Context context) {
        super(context);
        init();
    }
    
    public CameraGLSurfaceView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }
    
    private void init() {
        setEGLContextClientVersion(2);
        renderer = new CameraRenderer();
        renderer.setOnSurfaceTextureCreatedListener(new CameraRenderer.OnSurfaceTextureCreatedListener() {
            @Override
            public void onSurfaceTextureCreated(SurfaceTexture surfaceTexture) {
                cameraSurface = new Surface(surfaceTexture);
                if (surfaceReadyListener != null) {
                    surfaceReadyListener.onSurfaceReady(cameraSurface);
                }
            }
        });
        setRenderer(renderer);
        setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
    }
    
    public void setOnSurfaceReadyListener(OnSurfaceReadyListener listener) {
        this.surfaceReadyListener = listener;
    }
    
    public void setFilter(FilterType filter) {
        queueEvent(new Runnable() {
            @Override
            public void run() {
                renderer.setFilter(filter);
            }
        });
        requestRender();
    }
    
    public void setBrightness(float brightness) {
        queueEvent(new Runnable() {
            @Override
            public void run() {
                renderer.setBrightness(brightness);
            }
        });
        requestRender();
    }
    
    public void setContrast(float contrast) {
        queueEvent(new Runnable() {
            @Override
            public void run() {
                renderer.setContrast(contrast);
            }
        });
        requestRender();
    }
    
    public FilterType getCurrentFilter() {
        return renderer != null ? renderer.getCurrentFilter() : FilterType.NONE;
    }
    
    public float getBrightness() {
        return renderer != null ? renderer.getBrightness() : 0.0f;
    }
    
    public float getContrast() {
        return renderer != null ? renderer.getContrast() : 1.0f;
    }
    
    public SurfaceTexture getCameraSurfaceTexture() {
        return renderer != null ? renderer.getSurfaceTexture() : null;
    }
    
    public void startRender() {
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
    }
    
    public void stopRender() {
        setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
    }
    
    @Override
    public void onPause() {
        super.onPause();
        if (renderer != null) {
            queueEvent(new Runnable() {
                @Override
                public void run() {
                    renderer.release();
                }
            });
        }
    }
}