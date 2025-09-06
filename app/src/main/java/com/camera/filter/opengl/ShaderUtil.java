package com.camera.filter.opengl;

import android.opengl.GLES20;
import android.util.Log;

public class ShaderUtil {
    private static final String TAG = "ShaderUtil";
    
    // 顶点着色器
    public static final String VERTEX_SHADER = 
        "attribute vec4 aPosition;\n" +
        "attribute vec2 aTextureCoord;\n" +
        "varying vec2 vTextureCoord;\n" +
        "void main() {\n" +
        "    gl_Position = aPosition;\n" +
        "    vTextureCoord = aTextureCoord;\n" +
        "}";
    
    // 基础片段着色器（无滤镜）
    public static final String FRAGMENT_SHADER_BASE =
        "#extension GL_OES_EGL_image_external : require\n" +
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform samplerExternalOES sTexture;\n" +
        "void main() {\n" +
        "    gl_FragColor = texture2D(sTexture, vTextureCoord);\n" +
        "}";
    
    // 灰度滤镜片段着色器
    public static final String FRAGMENT_SHADER_GRAYSCALE =
        "#extension GL_OES_EGL_image_external : require\n" +
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform samplerExternalOES sTexture;\n" +
        "void main() {\n" +
        "    vec4 color = texture2D(sTexture, vTextureCoord);\n" +
        "    float gray = dot(color.rgb, vec3(0.299, 0.587, 0.114));\n" +
        "    gl_FragColor = vec4(gray, gray, gray, color.a);\n" +
        "}";
    
    // 棕褐色滤镜片段着色器
    public static final String FRAGMENT_SHADER_SEPIA =
        "#extension GL_OES_EGL_image_external : require\n" +
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform samplerExternalOES sTexture;\n" +
        "void main() {\n" +
        "    vec4 color = texture2D(sTexture, vTextureCoord);\n" +
        "    float r = color.r;\n" +
        "    float g = color.g;\n" +
        "    float b = color.b;\n" +
        "    gl_FragColor = vec4(\n" +
        "        min(1.0, (r * 0.393) + (g * 0.769) + (b * 0.189)),\n" +
        "        min(1.0, (r * 0.349) + (g * 0.686) + (b * 0.168)),\n" +
        "        min(1.0, (r * 0.272) + (g * 0.534) + (b * 0.131)),\n" +
        "        color.a\n" +
        "    );\n" +
        "}";
    
    // 反色滤镜片段着色器
    public static final String FRAGMENT_SHADER_INVERT =
        "#extension GL_OES_EGL_image_external : require\n" +
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform samplerExternalOES sTexture;\n" +
        "void main() {\n" +
        "    vec4 color = texture2D(sTexture, vTextureCoord);\n" +
        "    gl_FragColor = vec4(1.0 - color.rgb, color.a);\n" +
        "}";
    
    // 亮度调节滤镜片段着色器
    public static final String FRAGMENT_SHADER_BRIGHTNESS =
        "#extension GL_OES_EGL_image_external : require\n" +
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform samplerExternalOES sTexture;\n" +
        "uniform float uBrightness;\n" +
        "void main() {\n" +
        "    vec4 color = texture2D(sTexture, vTextureCoord);\n" +
        "    gl_FragColor = vec4(color.rgb + uBrightness, color.a);\n" +
        "}";
    
    // 对比度调节滤镜片段着色器
    public static final String FRAGMENT_SHADER_CONTRAST =
        "#extension GL_OES_EGL_image_external : require\n" +
        "precision mediump float;\n" +
        "varying vec2 vTextureCoord;\n" +
        "uniform samplerExternalOES sTexture;\n" +
        "uniform float uContrast;\n" +
        "void main() {\n" +
        "    vec4 color = texture2D(sTexture, vTextureCoord);\n" +
        "    gl_FragColor = vec4(((color.rgb - 0.5) * uContrast + 0.5), color.a);\n" +
        "}";
    
    /**
     * 加载着色器
     */
    public static int loadShader(int type, String shaderCode) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, shaderCode);
        GLES20.glCompileShader(shader);
        
        // 检查编译状态
        int[] compiled = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0);
        if (compiled[0] == 0) {
            String error = GLES20.glGetShaderInfoLog(shader);
            Log.e(TAG, "着色器编译失败: " + error);
            GLES20.glDeleteShader(shader);
            return 0;
        }
        
        return shader;
    }
    
    /**
     * 创建着色器程序
     */
    public static int createProgram(String vertexSource, String fragmentSource) {
        int vertexShader = loadShader(GLES20.GL_VERTEX_SHADER, vertexSource);
        if (vertexShader == 0) {
            return 0;
        }
        
        int fragmentShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource);
        if (fragmentShader == 0) {
            GLES20.glDeleteShader(vertexShader);
            return 0;
        }
        
        int program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, vertexShader);
        GLES20.glAttachShader(program, fragmentShader);
        GLES20.glLinkProgram(program);
        
        // 检查链接状态
        int[] linkStatus = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] != GLES20.GL_TRUE) {
            String error = GLES20.glGetProgramInfoLog(program);
            Log.e(TAG, "着色器程序链接失败: " + error);
            GLES20.glDeleteProgram(program);
            return 0;
        }
        
        // 清理着色器
        GLES20.glDeleteShader(vertexShader);
        GLES20.glDeleteShader(fragmentShader);
        
        return program;
    }
    
    /**
     * 检查OpenGL错误
     */
    public static void checkGlError(String operation) {
        int error = GLES20.glGetError();
        if (error != GLES20.GL_NO_ERROR) {
            Log.e(TAG, operation + ": glError " + error);
            throw new RuntimeException(operation + ": glError " + error);
        }
    }
}