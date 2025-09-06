package com.camera.filter.opengl;

import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.util.Log;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class CameraRenderer implements GLSurfaceView.Renderer {
    private static final String TAG = "CameraRenderer";
    
    private SurfaceTexture surfaceTexture;
    private int textureId;
    private int program;
    
    private int aPositionHandle;
    private int aTextureCoordHandle;
    private int uMatrixHandle;
    private int uBrightnessHandle;
    private int uContrastHandle;
    
    private FloatBuffer vertexBuffer;
    private FloatBuffer textureBuffer;
    private float[] projectionMatrix = new float[16];
    
    private FilterType currentFilter = FilterType.NONE;
    private float brightness = 0.0f; // -1.0 到 1.0
    private float contrast = 1.0f;   // 0.0 到 2.0
    
    // 顶点坐标
    private final float[] vertexCoords = {
        -1.0f, -1.0f,   // 左下角
         1.0f, -1.0f,   // 右下角
        -1.0f,  1.0f,   // 左上角
         1.0f,  1.0f    // 右上角
    };
    
    // 纹理坐标
    private final float[] textureCoords = {
        0.0f, 1.0f,     // 左下角
        1.0f, 1.0f,     // 右下角
        0.0f, 0.0f,     // 左上角
        1.0f, 0.0f      // 右上角
    };
    
    public interface OnSurfaceTextureCreatedListener {
        void onSurfaceTextureCreated(SurfaceTexture surfaceTexture);
    }
    
    private OnSurfaceTextureCreatedListener listener;
    
    public void setOnSurfaceTextureCreatedListener(OnSurfaceTextureCreatedListener listener) {
        this.listener = listener;
    }
    
    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        
        initBuffers();
        createTexture();
        createShaderProgram();
    }
    
    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        Matrix.setIdentityM(projectionMatrix, 0);
    }
    
    @Override
    public void onDrawFrame(GL10 gl) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        
        if (surfaceTexture != null) {
            surfaceTexture.updateTexImage();
        }
        
        if (program != 0) {
            GLES20.glUseProgram(program);
            
            // 设置顶点坐标
            GLES20.glEnableVertexAttribArray(aPositionHandle);
            GLES20.glVertexAttribPointer(aPositionHandle, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer);
            
            // 设置纹理坐标
            GLES20.glEnableVertexAttribArray(aTextureCoordHandle);
            GLES20.glVertexAttribPointer(aTextureCoordHandle, 2, GLES20.GL_FLOAT, false, 0, textureBuffer);
            
            // 设置矩阵
            if (uMatrixHandle >= 0) {
                GLES20.glUniformMatrix4fv(uMatrixHandle, 1, false, projectionMatrix, 0);
            }
            
            // 设置滤镜参数
            if (uBrightnessHandle >= 0) {
                GLES20.glUniform1f(uBrightnessHandle, brightness);
            }
            if (uContrastHandle >= 0) {
                GLES20.glUniform1f(uContrastHandle, contrast);
            }
            
            // 绑定纹理
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
            
            // 绘制
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            
            // 禁用顶点数组
            GLES20.glDisableVertexAttribArray(aPositionHandle);
            GLES20.glDisableVertexAttribArray(aTextureCoordHandle);
        }
    }
    
    private void initBuffers() {
        // 顶点缓冲区
        ByteBuffer bb = ByteBuffer.allocateDirect(vertexCoords.length * 4);
        bb.order(ByteOrder.nativeOrder());
        vertexBuffer = bb.asFloatBuffer();
        vertexBuffer.put(vertexCoords);
        vertexBuffer.position(0);
        
        // 纹理缓冲区
        ByteBuffer tb = ByteBuffer.allocateDirect(textureCoords.length * 4);
        tb.order(ByteOrder.nativeOrder());
        textureBuffer = tb.asFloatBuffer();
        textureBuffer.put(textureCoords);
        textureBuffer.position(0);
    }
    
    private void createTexture() {
        int[] textures = new int[1];
        GLES20.glGenTextures(1, textures, 0);
        textureId = textures[0];
        
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId);
        GLES20.glTexParameterf(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameterf(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        
        surfaceTexture = new SurfaceTexture(textureId);
        if (listener != null) {
            listener.onSurfaceTextureCreated(surfaceTexture);
        }
    }
    
    private void createShaderProgram() {
        program = ShaderUtil.createProgram(ShaderUtil.VERTEX_SHADER, currentFilter.getFragmentShader());
        if (program == 0) {
            Log.e(TAG, "创建着色器程序失败");
            return;
        }
        
        // 获取着色器变量句柄
        aPositionHandle = GLES20.glGetAttribLocation(program, "aPosition");
        aTextureCoordHandle = GLES20.glGetAttribLocation(program, "aTextureCoord");
        uMatrixHandle = GLES20.glGetUniformLocation(program, "uMatrix");
        uBrightnessHandle = GLES20.glGetUniformLocation(program, "uBrightness");
        uContrastHandle = GLES20.glGetUniformLocation(program, "uContrast");
        
        ShaderUtil.checkGlError("创建着色器程序");
    }
    
    public void setFilter(FilterType filter) {
        this.currentFilter = filter;
        if (program != 0) {
            GLES20.glDeleteProgram(program);
            program = 0;
        }
        createShaderProgram();
    }
    
    public void setBrightness(float brightness) {
        this.brightness = Math.max(-1.0f, Math.min(1.0f, brightness));
    }
    
    public void setContrast(float contrast) {
        this.contrast = Math.max(0.0f, Math.min(2.0f, contrast));
    }
    
    public FilterType getCurrentFilter() {
        return currentFilter;
    }
    
    public float getBrightness() {
        return brightness;
    }
    
    public float getContrast() {
        return contrast;
    }
    
    public SurfaceTexture getSurfaceTexture() {
        return surfaceTexture;
    }
    
    public void release() {
        if (surfaceTexture != null) {
            surfaceTexture.release();
        }
        if (program != 0) {
            GLES20.glDeleteProgram(program);
        }
        GLES20.glDeleteTextures(1, new int[]{textureId}, 0);
    }
}