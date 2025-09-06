package com.camera.filter;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.SurfaceTexture;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.camera.filter.camera.Camera2Manager;
import com.camera.filter.capture.FilteredPhotoCapture;
import com.camera.filter.capture.FilteredVideoRecorder;
import com.camera.filter.opengl.FilterType;
import com.camera.filter.view.CameraGLSurfaceView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements Camera2Manager.CameraCallback {
    
    private static final String TAG = "MainActivity";
    private static final int REQUEST_PERMISSIONS = 100;
    
    private static final String[] REQUIRED_PERMISSIONS = {
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.WRITE_EXTERNAL_STORAGE
    };
    
    // UI组件
    private CameraGLSurfaceView glSurfaceView;
    private ImageButton btnCapture;
    private ImageButton btnRecord;
    private Button btnSwitchCamera;
    private TextView tvRecordingStatus;
    private LinearLayout filterContainer;
    private SeekBar seekBarBrightness;
    private SeekBar seekBarContrast;
    private LinearLayout parameterControls;
    
    // 相机和渲染组件
    private Camera2Manager cameraManager;
    private FilteredPhotoCapture photoCapture;
    private FilteredVideoRecorder videoRecorder;
    
    // 状态变量
    private boolean isRecording = false;
    private FilterType currentFilter = FilterType.NONE;
    private Handler mainHandler = new Handler(Looper.getMainLooper());
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        
        initViews();
        initCamera();
        setupFilterButtons();
        setupSeekBars();
        
        if (hasPermissions()) {
            startCamera();
        } else {
            requestPermissions();
        }
    }
    
    private void initViews() {
        glSurfaceView = findViewById(R.id.glSurfaceView);
        btnCapture = findViewById(R.id.btnCapture);
        btnRecord = findViewById(R.id.btnRecord);
        btnSwitchCamera = findViewById(R.id.btnSwitchCamera);
        tvRecordingStatus = findViewById(R.id.tvRecordingStatus);
        filterContainer = findViewById(R.id.filterContainer);
        seekBarBrightness = findViewById(R.id.seekBarBrightness);
        seekBarContrast = findViewById(R.id.seekBarContrast);
        parameterControls = findViewById(R.id.parameterControls);
        
        // 设置点击事件
        btnCapture.setOnClickListener(v -> capturePhoto());
        btnRecord.setOnClickListener(v -> toggleRecording());
        btnSwitchCamera.setOnClickListener(v -> switchCamera());
    }
    
    private void initCamera() {
        cameraManager = new Camera2Manager(this);
        cameraManager.setCallback(this);
        
        photoCapture = new FilteredPhotoCapture(4000, 3000);
        videoRecorder = new FilteredVideoRecorder(1920, 1080);
        videoRecorder.setCallback(new FilteredVideoRecorder.RecordingCallback() {
            @Override
            public void onRecordingStarted() {
                mainHandler.post(() -> {
                    isRecording = true;
                    btnRecord.setSelected(true);
                    tvRecordingStatus.setText(R.string.recording);
                    tvRecordingStatus.setVisibility(View.VISIBLE);
                });
            }
            
            @Override
            public void onRecordingStopped(File file) {
                mainHandler.post(() -> {
                    isRecording = false;
                    btnRecord.setSelected(false);
                    tvRecordingStatus.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "视频已保存: " + file.getName(), Toast.LENGTH_SHORT).show();
                });
            }
            
            @Override
            public void onRecordingError(String error) {
                mainHandler.post(() -> {
                    isRecording = false;
                    btnRecord.setSelected(false);
                    tvRecordingStatus.setVisibility(View.GONE);
                    Toast.makeText(MainActivity.this, "录制失败: " + error, Toast.LENGTH_SHORT).show();
                });
            }
        });
        
        glSurfaceView.setOnSurfaceReadyListener(new CameraGLSurfaceView.OnSurfaceReadyListener() {
            @Override
            public void onSurfaceReady(Surface surface) {
                if (cameraManager != null) {
                    cameraManager.createPreviewSession(surface);
                }
            }
        });
    }
    
    private void setupFilterButtons() {
        FilterType[] filters = FilterType.getAvailableFilters();
        
        for (FilterType filter : filters) {
            Button filterBtn = new Button(this);
            filterBtn.setText(filter.getName());
            filterBtn.setTextColor(getColor(R.color.white));
            filterBtn.setBackground(getDrawable(R.drawable.btn_round));
            
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            );
            params.setMargins(8, 0, 8, 0);
            filterBtn.setLayoutParams(params);
            
            filterBtn.setOnClickListener(v -> applyFilter(filter));
            filterContainer.addView(filterBtn);
        }
    }
    
    private void setupSeekBars() {
        seekBarBrightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    float brightness = (progress - 100) / 100.0f; // -1.0 到 1.0
                    glSurfaceView.setBrightness(brightness);
                    videoRecorder.setBrightness(brightness);
                }
            }
            
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        
        seekBarContrast.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    float contrast = progress / 100.0f * 2.0f; // 0.0 到 2.0
                    glSurfaceView.setContrast(contrast);
                    videoRecorder.setContrast(contrast);
                }
            }
            
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }
    
    private void applyFilter(FilterType filter) {
        currentFilter = filter;
        glSurfaceView.setFilter(filter);
        videoRecorder.setFilter(filter);
        
        // 显示或隐藏参数控制
        if (filter == FilterType.BRIGHTNESS || filter == FilterType.CONTRAST) {
            parameterControls.setVisibility(View.VISIBLE);
        } else {
            parameterControls.setVisibility(View.GONE);
        }
    }
    
    private void capturePhoto() {
        if (cameraManager == null || glSurfaceView == null) return;
        
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        String fileName = "IMG_" + timeStamp + ".jpg";
        File outputFile = new File(getExternalFilesDir(null), fileName);
        
        // 从renderer获取SurfaceTexture进行拍照
        // 注意：实际应用中需要正确获取SurfaceTexture
        // 这里暂时跳过拍照功能的实现，因为需要更复杂的处理
        Toast.makeText(this, "拍照功能需要进一步完善", Toast.LENGTH_SHORT).show();
        return;
        
        /*
        SurfaceTexture surfaceTexture = null; // TODO: 从GLSurfaceView正确获取
        
        photoCapture.captureFilteredPhoto(
            surfaceTexture,
            currentFilter,
            glSurfaceView.getBrightness(),
            glSurfaceView.getContrast(),
            outputFile,
            new FilteredPhotoCapture.CaptureCallback() {
                @Override
                public void onCaptureSuccess(File file) {
                    mainHandler.post(() -> 
                        Toast.makeText(MainActivity.this, "照片已保存: " + file.getName(), Toast.LENGTH_SHORT).show()
                    );
                }
                
                @Override
                public void onCaptureError(String error) {
                    mainHandler.post(() -> 
                        Toast.makeText(MainActivity.this, "拍照失败: " + error, Toast.LENGTH_SHORT).show()
                    );
                }
            }
        );
        */
    }
    
    private void toggleRecording() {
        if (isRecording) {
            videoRecorder.stopRecording();
        } else {
            String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            String fileName = "VID_" + timeStamp + ".mp4";
            File outputFile = new File(getExternalFilesDir(null), fileName);
            
            videoRecorder.startRecording(outputFile);
        }
    }
    
    private void switchCamera() {
        if (cameraManager != null) {
            cameraManager.switchCamera();
            startCamera();
        }
    }
    
    private void startCamera() {
        if (cameraManager != null && glSurfaceView != null) {
            // 使用虚拟的SurfaceTexture来初始化相机，实际的Surface会在GLSurfaceView准备好后设置
            SurfaceTexture dummyTexture = new SurfaceTexture(0);
            cameraManager.openCamera(dummyTexture);
            glSurfaceView.startRender();
        }
    }
    
    private boolean hasPermissions() {
        for (String permission : REQUIRED_PERMISSIONS) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }
    
    private void requestPermissions() {
        ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_PERMISSIONS);
    }
    
    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        
        if (requestCode == REQUEST_PERMISSIONS) {
            if (hasPermissions()) {
                startCamera();
            } else {
                Toast.makeText(this, R.string.permission_denied, Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }
    
    // Camera2Manager.CameraCallback 实现
    @Override
    public void onCameraOpened() {
        Log.d(TAG, "相机已打开");
    }
    
    @Override
    public void onCameraDisconnected() {
        Log.d(TAG, "相机已断开");
    }
    
    @Override
    public void onCameraError(String error) {
        Log.e(TAG, "相机错误: " + error);
        mainHandler.post(() -> 
            Toast.makeText(this, "相机错误: " + error, Toast.LENGTH_SHORT).show()
        );
    }
    
    @Override
    public void onPhotoTaken(File file) {
        mainHandler.post(() -> 
            Toast.makeText(this, "照片已保存: " + file.getName(), Toast.LENGTH_SHORT).show()
        );
    }
    
    @Override
    public void onVideoRecordingStarted() {
        Log.d(TAG, "开始录制视频");
    }
    
    @Override
    public void onVideoRecordingStopped(File file) {
        mainHandler.post(() -> 
            Toast.makeText(this, "视频已保存: " + file.getName(), Toast.LENGTH_SHORT).show()
        );
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        if (glSurfaceView != null) {
            glSurfaceView.onResume();
        }
    }
    
    @Override
    protected void onPause() {
        super.onPause();
        if (glSurfaceView != null) {
            glSurfaceView.onPause();
        }
        if (isRecording) {
            videoRecorder.stopRecording();
        }
    }
    
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraManager != null) {
            cameraManager.closeCamera();
        }
    }
}