package com.camera.filter.camera;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.util.Size;
import android.view.Surface;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.*;

public class Camera2Manager {
    private static final String TAG = "Camera2Manager";
    
    private Context context;
    private CameraManager cameraManager;
    private CameraDevice cameraDevice;
    private CameraCaptureSession captureSession;
    private Handler backgroundHandler;
    private HandlerThread backgroundThread;
    
    private String cameraId = "0";
    private ImageReader imageReader;
    private MediaRecorder mediaRecorder;
    
    private boolean isRecording = false;
    private Size previewSize = new Size(1920, 1080);
    private Size captureSize = new Size(4000, 3000);
    private Surface currentPreviewSurface;
    
    // 回调接口
    public interface CameraCallback {
        void onCameraOpened();
        void onCameraDisconnected();
        void onCameraError(String error);
        void onPhotoTaken(File file);
        void onVideoRecordingStarted();
        void onVideoRecordingStopped(File file);
    }
    
    private CameraCallback callback;
    
    public Camera2Manager(Context context) {
        this.context = context;
        this.cameraManager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
    }
    
    public void setCallback(CameraCallback callback) {
        this.callback = callback;
    }
    
    private void startBackgroundThread() {
        backgroundThread = new HandlerThread("CameraBackground");
        backgroundThread.start();
        backgroundHandler = new Handler(backgroundThread.getLooper());
    }
    
    private void stopBackgroundThread() {
        if (backgroundThread != null) {
            backgroundThread.quitSafely();
            try {
                backgroundThread.join();
                backgroundThread = null;
                backgroundHandler = null;
            } catch (InterruptedException e) {
                Log.e(TAG, "停止后台线程时出错", e);
            }
        }
    }
    
    public void openCamera(SurfaceTexture surfaceTexture) {
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.CAMERA) 
            != PackageManager.PERMISSION_GRANTED) {
            if (callback != null) {
                callback.onCameraError("没有相机权限");
            }
            return;
        }
        
        startBackgroundThread();
        setupImageReader();
        
        try {
            CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(cameraId);
            StreamConfigurationMap map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            
            // 设置预览尺寸
            if (map != null) {
                Size[] previewSizes = map.getOutputSizes(SurfaceTexture.class);
                previewSize = chooseOptimalSize(previewSizes, 1920, 1080);
                surfaceTexture.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
                
                // 设置拍照尺寸
                Size[] captureSizes = map.getOutputSizes(ImageFormat.JPEG);
                captureSize = chooseOptimalSize(captureSizes, 4000, 3000);
            }

            cameraManager.openCamera(cameraId, stateCallback, backgroundHandler);
        } catch (CameraAccessException e) {
            Log.e(TAG, "打开相机失败", e);
            if (callback != null) {
                callback.onCameraError("打开相机失败: " + e.getMessage());
            }
        }
    }
    
    private void setupImageReader() {
        imageReader = ImageReader.newInstance(captureSize.getWidth(), captureSize.getHeight(), 
            ImageFormat.JPEG, 1);
        imageReader.setOnImageAvailableListener(imageReaderListener, backgroundHandler);
    }
    
    private final CameraDevice.StateCallback stateCallback = new CameraDevice.StateCallback() {
        @Override
        public void onOpened(@NonNull CameraDevice camera) {
            cameraDevice = camera;
            if (callback != null) {
                callback.onCameraOpened();
            }
        }
        
        @Override
        public void onDisconnected(@NonNull CameraDevice camera) {
            camera.close();
            cameraDevice = null;
            if (callback != null) {
                callback.onCameraDisconnected();
            }
        }
        
        @Override
        public void onError(@NonNull CameraDevice camera, int error) {
            camera.close();
            cameraDevice = null;
            if (callback != null) {
                callback.onCameraError("相机错误: " + error);
            }
        }
    };
    
    public void createPreviewSession(Surface previewSurface) {
        try {
            currentPreviewSurface = previewSurface;
            List<Surface> surfaces = new ArrayList<>();
            surfaces.add(previewSurface);
            if (imageReader != null && imageReader.getSurface() != null) {
                surfaces.add(imageReader.getSurface());
            }

            List<OutputConfiguration> outputConfigs = new ArrayList<>();
            for (Surface surface : surfaces) {
                outputConfigs.add(new OutputConfiguration(surface));

            }

            SessionConfiguration sessionConfig = new SessionConfiguration(
                    SessionConfiguration.SESSION_REGULAR,
                    outputConfigs,
                    context.getMainExecutor(),
                    sessionStateCallback
            );

            if (cameraDevice != null) {
                cameraDevice.createCaptureSession(sessionConfig);
            }
        } catch (CameraAccessException e) {
            Log.e(TAG, "创建预览会话失败", e);
            if (callback != null) {
                callback.onCameraError("创建预览会话失败: " + e.getMessage());
            }
        }
    }
    
    private final CameraCaptureSession.StateCallback sessionStateCallback = 
        new CameraCaptureSession.StateCallback() {
        @Override
        public void onConfigured(@NonNull CameraCaptureSession session) {
            captureSession = session;
            startPreview();
        }
        
        @Override
        public void onConfigureFailed(@NonNull CameraCaptureSession session) {
            Log.e(TAG, "配置会话失败");
            if (callback != null) {
                callback.onCameraError("配置会话失败");
            }
        }
    };
    
    private void startPreview() {
        try {
            if (cameraDevice == null || currentPreviewSurface == null) return;
            
            CaptureRequest.Builder requestBuilder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            requestBuilder.addTarget(currentPreviewSurface);
            
            // 设置自动对焦和自动曝光
            requestBuilder.set(CaptureRequest.CONTROL_AF_MODE, 
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            requestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH);
            
            captureSession.setRepeatingRequest(requestBuilder.build(), null, backgroundHandler);
        } catch (CameraAccessException e) {
            Log.e(TAG, "开始预览失败", e);
        }
    }
    
    public void capturePhoto() {
        try {
            if (cameraDevice == null || imageReader == null) return;
            
            CaptureRequest.Builder requestBuilder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            requestBuilder.addTarget(imageReader.getSurface());
            
            // 设置拍照参数
            requestBuilder.set(CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            requestBuilder.set(CaptureRequest.CONTROL_AE_MODE,
                CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH);
            requestBuilder.set(CaptureRequest.JPEG_ORIENTATION, 0);
            
            captureSession.capture(requestBuilder.build(), captureCallback, backgroundHandler);
        } catch (CameraAccessException e) {
            Log.e(TAG, "拍照失败", e);
            if (callback != null) {
                callback.onCameraError("拍照失败: " + e.getMessage());
            }
        }
    }
    
    private final CameraCaptureSession.CaptureCallback captureCallback = 
        new CameraCaptureSession.CaptureCallback() {
        @Override
        public void onCaptureCompleted(@NonNull CameraCaptureSession session,
                                     @NonNull CaptureRequest request,
                                     @NonNull TotalCaptureResult result) {
            Log.d(TAG, "照片拍摄完成");
        }
    };
    
    private final ImageReader.OnImageAvailableListener imageReaderListener = 
        new ImageReader.OnImageAvailableListener() {
        @Override
        public void onImageAvailable(ImageReader reader) {
            Image image = reader.acquireLatestImage();
            if (backgroundHandler != null) {
                backgroundHandler.post(() -> saveImage(image));
            }
        }
    };
    
    private void saveImage(Image image) {
        ByteBuffer buffer = image.getPlanes()[0].getBuffer();
        byte[] bytes = new byte[buffer.remaining()];
        buffer.get(bytes);
        
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        String fileName = "IMG_" + timeStamp + ".jpg";
        File file = new File(context.getExternalFilesDir(null), fileName);
        
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(bytes);
            if (callback != null) {
                callback.onPhotoTaken(file);
            }
        } catch (IOException e) {
            Log.e(TAG, "保存图片失败", e);
            if (callback != null) {
                callback.onCameraError("保存图片失败: " + e.getMessage());
            }
        } finally {
            image.close();
        }
    }
    
    public void startRecording() {
        if (isRecording || cameraDevice == null) return;

        try {
            setupMediaRecorder();

            List<Surface> surfaces = new ArrayList<>();
            surfaces.add(currentPreviewSurface);
            if (mediaRecorder != null) {
                surfaces.add(mediaRecorder.getSurface());
            }

            CaptureRequest.Builder requestBuilder = cameraDevice.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
            for (Surface surface : surfaces) {
                requestBuilder.addTarget(surface);
            }

            List<OutputConfiguration> outputConfigs = new ArrayList<>();
            for (Surface surface : surfaces) {
                outputConfigs.add(new OutputConfiguration(surface));
            }

            SessionConfiguration sessionConfig = new SessionConfiguration(
                    SessionConfiguration.SESSION_REGULAR,
                    outputConfigs,
                    context.getMainExecutor(),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(@NonNull CameraCaptureSession session) {
                            captureSession = session;
                            try {
                                session.setRepeatingRequest(requestBuilder.build(), null, backgroundHandler);
                                if (mediaRecorder != null) {
                                    mediaRecorder.start();
                                }
                                isRecording = true;
                                if (callback != null) {
                                    callback.onVideoRecordingStarted();
                                }
                            } catch (Exception e) {
                                Log.e(TAG, "开始录制失败", e);
                                if (callback != null) {
                                    callback.onCameraError("开始录制失败: " + e.getMessage());
                                }
                            }
                        }

                        @Override
                        public void onConfigureFailed(@NonNull CameraCaptureSession session) {
                            if (callback != null) {
                                callback.onCameraError("录制会话配置失败");
                            }
                        }
                    }
            );

            cameraDevice.createCaptureSession(sessionConfig);
        } catch (Exception e) {
            Log.e(TAG, "设置录制失败", e);
            if (callback != null) {
                callback.onCameraError("设置录制失败: " + e.getMessage());
            }
        }

    }
    
    private void setupMediaRecorder() throws IOException {
        mediaRecorder = new MediaRecorder();
        mediaRecorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        String fileName = "VID_" + timeStamp + ".mp4";
        File file = new File(context.getExternalFilesDir(null), fileName);
        mediaRecorder.setOutputFile(file.getAbsolutePath());
        
        mediaRecorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        mediaRecorder.setVideoSize(previewSize.getWidth(), previewSize.getHeight());
        mediaRecorder.setVideoFrameRate(30);
        mediaRecorder.setVideoEncodingBitRate(10000000);
        mediaRecorder.setAudioEncodingBitRate(128000);
        mediaRecorder.setAudioSamplingRate(44100);
        
        mediaRecorder.prepare();
    }
    
    public void stopRecording() {
        if (!isRecording || mediaRecorder == null) return;
        
        try {
            mediaRecorder.stop();
            mediaRecorder.release();
            mediaRecorder = null;
            isRecording = false;
            
            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            String fileName = "VID_" + timeStamp + ".mp4";
            File file = new File(context.getExternalFilesDir(null), fileName);
            if (callback != null) {
                callback.onVideoRecordingStopped(file);
            }
        } catch (Exception e) {
            Log.e(TAG, "停止录制失败", e);
            if (callback != null) {
                callback.onCameraError("停止录制失败: " + e.getMessage());
            }
        }
    }
    
    public void switchCamera() {
        closeCamera();
        cameraId = cameraId.equals("0") ? "1" : "0";
    }
    
    public void closeCamera() {
        if (captureSession != null) {
            captureSession.close();
            captureSession = null;
        }
        
        if (cameraDevice != null) {
            cameraDevice.close();
            cameraDevice = null;
        }
        
        if (imageReader != null) {
            imageReader.close();
            imageReader = null;
        }
        
        if (mediaRecorder != null) {
            mediaRecorder.release();
            mediaRecorder = null;
        }
        
        stopBackgroundThread();
    }
    
    private Size chooseOptimalSize(Size[] sizes, int maxWidth, int maxHeight) {
        if (sizes == null || sizes.length == 0) {
            return new Size(maxWidth, maxHeight);
        }
        
        List<Size> bigEnough = new ArrayList<>();
        for (Size size : sizes) {
            if (size.getWidth() <= maxWidth && size.getHeight() <= maxHeight) {
                bigEnough.add(size);
            }
        }
        
        if (!bigEnough.isEmpty()) {
            return Collections.max(bigEnough, (lhs, rhs) -> 
                Integer.compare(lhs.getWidth() * lhs.getHeight(), rhs.getWidth() * rhs.getHeight()));
        } else {
            return sizes[0];
        }
    }
    
    public String getCameraId() {
        return cameraId;
    }
    
    public boolean isRecording() {
        return isRecording;
    }
}