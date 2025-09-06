package com.camera.filter.capture;

import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.util.Log;
import android.view.Surface;

import com.camera.filter.opengl.CameraRenderer;
import com.camera.filter.opengl.FilterType;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.IntBuffer;

public class FilteredPhotoCapture {
    private static final String TAG = "FilteredPhotoCapture";
    
    private EGLDisplay eglDisplay;
    private EGLContext eglContext;
    private EGLSurface eglSurface;
    private Surface surface;
    private CameraRenderer renderer;
    
    private int width;
    private int height;
    
    public interface CaptureCallback {
        void onCaptureSuccess(File file);
        void onCaptureError(String error);
    }
    
    public FilteredPhotoCapture(int width, int height) {
        this.width = width;
        this.height = height;
    }
    
    public boolean initEGL() {
        try {
            // 获取EGL显示
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                Log.e(TAG, "无法获取EGL显示");
                return false;
            }
            
            // 初始化EGL
            int[] version = new int[2];
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                Log.e(TAG, "无法初始化EGL");
                return false;
            }
            
            // 配置EGL
            int[] attribList = {
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_NONE
            };
            
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfigs = new int[1];
            if (!EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, configs.length, numConfigs, 0)) {
                Log.e(TAG, "无法选择EGL配置");
                return false;
            }
            
            // 创建EGL上下文
            int[] contextAttribs = {
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            };
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0);
            if (eglContext == EGL14.EGL_NO_CONTEXT) {
                Log.e(TAG, "无法创建EGL上下文");
                return false;
            }
            
            // 创建离屏Surface
            int[] surfaceAttribs = {
                EGL14.EGL_WIDTH, width,
                EGL14.EGL_HEIGHT, height,
                EGL14.EGL_NONE
            };
            eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, configs[0], surfaceAttribs, 0);
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                Log.e(TAG, "无法创建EGL Surface");
                return false;
            }
            
            // 使EGL上下文成为当前上下文
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                Log.e(TAG, "无法设置EGL上下文为当前上下文");
                return false;
            }
            
            return true;
        } catch (Exception e) {
            Log.e(TAG, "初始化EGL失败", e);
            return false;
        }
    }
    
    public void captureFilteredPhoto(SurfaceTexture cameraTexture, FilterType filter, 
                                   float brightness, float contrast, 
                                   File outputFile, CaptureCallback callback) {
        
        if (!initEGL()) {
            callback.onCaptureError("初始化EGL失败");
            return;
        }
        
        try {
            // 设置视口
            GLES20.glViewport(0, 0, width, height);
            GLES20.glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            
            // 创建渲染器
            renderer = new CameraRenderer();
            renderer.onSurfaceCreated(null, null);
            renderer.onSurfaceChanged(null, width, height);
            
            // 设置滤镜参数
            renderer.setFilter(filter);
            renderer.setBrightness(brightness);
            renderer.setContrast(contrast);
            
            // 更新相机纹理
            cameraTexture.updateTexImage();
            
            // 渲染一帧
            renderer.onDrawFrame(null);
            
            // 读取像素数据
            IntBuffer pixelBuffer = IntBuffer.allocate(width * height);
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuffer);
            
            // 创建Bitmap
            int[] pixels = pixelBuffer.array();
            // 垂直翻转图像（OpenGL和Android坐标系不同）
            int[] flippedPixels = new int[pixels.length];
            for (int i = 0; i < height; i++) {
                System.arraycopy(pixels, i * width, flippedPixels, (height - 1 - i) * width, width);
            }
            
            Bitmap bitmap = Bitmap.createBitmap(flippedPixels, width, height, Bitmap.Config.ARGB_8888);
            
            // 保存Bitmap到文件
            saveBitmapToFile(bitmap, outputFile);
            bitmap.recycle();
            
            callback.onCaptureSuccess(outputFile);
            
        } catch (Exception e) {
            Log.e(TAG, "拍照失败", e);
            callback.onCaptureError("拍照失败: " + e.getMessage());
        } finally {
            cleanup();
        }
    }
    
    private void saveBitmapToFile(Bitmap bitmap, File file) throws IOException {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(file);
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out);
        } finally {
            if (out != null) {
                out.close();
            }
        }
    }
    
    private void cleanup() {
        if (renderer != null) {
            renderer.release();
            renderer = null;
        }
        
        if (eglSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglDestroySurface(eglDisplay, eglSurface);
            eglSurface = EGL14.EGL_NO_SURFACE;
        }
        
        if (eglContext != EGL14.EGL_NO_CONTEXT) {
            EGL14.eglDestroyContext(eglDisplay, eglContext);
            eglContext = EGL14.EGL_NO_CONTEXT;
        }
        
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglTerminate(eglDisplay);
            eglDisplay = EGL14.EGL_NO_DISPLAY;
        }
    }
}