package com.camera.filter.capture;

import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.util.Log;
import android.view.Surface;

import com.camera.filter.opengl.CameraRenderer;
import com.camera.filter.opengl.FilterType;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

public class FilteredVideoRecorder {
    private static final String TAG = "FilteredVideoRecorder";
    
    private static final String MIME_TYPE = "video/avc";
    private static final int FRAME_RATE = 30;
    private static final int IFRAME_INTERVAL = 5;
    private static final int BIT_RATE = 8000000;
    
    private MediaCodec encoder;
    private MediaMuxer muxer;
    private Surface encoderSurface;
    private boolean isRecording = false;
    
    private EGLDisplay eglDisplay;
    private EGLContext eglContext;
    private EGLSurface eglSurface;
    private CameraRenderer renderer;
    
    private int width;
    private int height;
    private int videoTrackIndex = -1;
    private boolean muxerStarted = false;
    
    private FilterType currentFilter = FilterType.NONE;
    private float brightness = 0.0f;
    private float contrast = 1.0f;
    
    public interface RecordingCallback {
        void onRecordingStarted();
        void onRecordingStopped(File file);
        void onRecordingError(String error);
    }
    
    private RecordingCallback callback;
    
    public FilteredVideoRecorder(int width, int height) {
        this.width = width;
        this.height = height;
    }
    
    public void setCallback(RecordingCallback callback) {
        this.callback = callback;
    }
    
    public void setFilter(FilterType filter) {
        this.currentFilter = filter;
        if (renderer != null) {
            renderer.setFilter(filter);
        }
    }
    
    public void setBrightness(float brightness) {
        this.brightness = brightness;
        if (renderer != null) {
            renderer.setBrightness(brightness);
        }
    }
    
    public void setContrast(float contrast) {
        this.contrast = contrast;
        if (renderer != null) {
            renderer.setContrast(contrast);
        }
    }
    
    public boolean startRecording(File outputFile) {
        if (isRecording) {
            Log.w(TAG, "已经在录制中");
            return false;
        }
        
        try {
            // 准备编码器
            if (!prepareEncoder()) {
                return false;
            }
            
            // 准备复用器
            if (!prepareMuxer(outputFile)) {
                return false;
            }
            
            // 初始化EGL
            if (!initEGL()) {
                return false;
            }
            
            // 创建渲染器
            setupRenderer();
            
            isRecording = true;
            if (callback != null) {
                callback.onRecordingStarted();
            }
            
            return true;
        } catch (Exception e) {
            Log.e(TAG, "开始录制失败", e);
            if (callback != null) {
                callback.onRecordingError("开始录制失败: " + e.getMessage());
            }
            cleanup();
            return false;
        }
    }
    
    public void stopRecording() {
        if (!isRecording) {
            return;
        }
        
        isRecording = false;
        
        try {
            // 发送结束帧
            encoder.signalEndOfInputStream();
            
            // 等待编码器完成
            drainEncoder(true);
            
            // 停止复用器
            if (muxerStarted) {
                muxer.stop();
            }
            
            if (callback != null) {
                // 这里需要传入实际的输出文件
                callback.onRecordingStopped(new File(""));
            }
        } catch (Exception e) {
            Log.e(TAG, "停止录制失败", e);
            if (callback != null) {
                callback.onRecordingError("停止录制失败: " + e.getMessage());
            }
        } finally {
            cleanup();
        }
    }
    
    private boolean prepareEncoder() {
        try {
            MediaFormat format = MediaFormat.createVideoFormat(MIME_TYPE, width, height);
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            format.setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE);
            format.setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE);
            format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, IFRAME_INTERVAL);
            
            encoder = MediaCodec.createEncoderByType(MIME_TYPE);
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoderSurface = encoder.createInputSurface();
            encoder.start();
            
            return true;
        } catch (Exception e) {
            Log.e(TAG, "准备编码器失败", e);
            return false;
        }
    }
    
    private boolean prepareMuxer(File outputFile) {
        try {
            muxer = new MediaMuxer(outputFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            return true;
        } catch (IOException e) {
            Log.e(TAG, "准备复用器失败", e);
            return false;
        }
    }
    
    private boolean initEGL() {
        try {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                Log.e(TAG, "无法获取EGL显示");
                return false;
            }
            
            int[] version = new int[2];
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                Log.e(TAG, "无法初始化EGL");
                return false;
            }
            
            int[] attribList = {
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_NONE
            };
            
            EGLConfig[] configs = new EGLConfig[1];
            int[] numConfigs = new int[1];
            if (!EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, configs.length, numConfigs, 0)) {
                Log.e(TAG, "无法选择EGL配置");
                return false;
            }
            
            int[] contextAttribs = {
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            };
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0);
            if (eglContext == EGL14.EGL_NO_CONTEXT) {
                Log.e(TAG, "无法创建EGL上下文");
                return false;
            }
            
            int[] surfaceAttribs = {EGL14.EGL_NONE};
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], encoderSurface, surfaceAttribs, 0);
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                Log.e(TAG, "无法创建EGL Surface");
                return false;
            }
            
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
    
    private void setupRenderer() {
        renderer = new CameraRenderer();
        renderer.onSurfaceCreated(null, null);
        renderer.onSurfaceChanged(null, width, height);
        renderer.setFilter(currentFilter);
        renderer.setBrightness(brightness);
        renderer.setContrast(contrast);
    }
    
    public void renderFrame(SurfaceTexture cameraTexture) {
        if (!isRecording || renderer == null) {
            return;
        }
        
        try {
            // 更新相机纹理
            cameraTexture.updateTexImage();
            
            // 渲染到编码器Surface
            renderer.onDrawFrame(null);
            
            // 交换缓冲区
            EGL14.eglSwapBuffers(eglDisplay, eglSurface);
            
            // 处理编码器输出
            drainEncoder(false);
        } catch (Exception e) {
            Log.e(TAG, "渲染帧失败", e);
        }
    }
    
    private void drainEncoder(boolean endOfStream) {
        MediaCodec.BufferInfo bufferInfo = new MediaCodec.BufferInfo();
        
        while (true) {
            int outputBufferIndex = encoder.dequeueOutputBuffer(bufferInfo, 0);
            
            if (outputBufferIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) {
                    break;
                }
            } else if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (muxerStarted) {
                    throw new RuntimeException("格式已经改变");
                }
                MediaFormat newFormat = encoder.getOutputFormat();
                videoTrackIndex = muxer.addTrack(newFormat);
                muxer.start();
                muxerStarted = true;
            } else if (outputBufferIndex >= 0) {
                ByteBuffer encodedData = encoder.getOutputBuffer(outputBufferIndex);
                if (encodedData == null) {
                    throw new RuntimeException("获取编码数据失败");
                }
                
                if ((bufferInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                    bufferInfo.size = 0;
                }
                
                if (bufferInfo.size != 0) {
                    if (!muxerStarted) {
                        throw new RuntimeException("复用器未启动");
                    }
                    
                    encodedData.position(bufferInfo.offset);
                    encodedData.limit(bufferInfo.offset + bufferInfo.size);
                    
                    muxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo);
                }
                
                encoder.releaseOutputBuffer(outputBufferIndex, false);
                
                if ((bufferInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    break;
                }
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
        
        if (encoderSurface != null) {
            encoderSurface.release();
            encoderSurface = null;
        }
        
        if (encoder != null) {
            encoder.stop();
            encoder.release();
            encoder = null;
        }
        
        if (muxer != null) {
            if (muxerStarted) {
                muxer.stop();
            }
            muxer.release();
            muxer = null;
        }
    }
    
    public boolean isRecording() {
        return isRecording;
    }
}