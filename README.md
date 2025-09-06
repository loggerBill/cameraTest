# Android 相机滤镜应用

这是一个使用Camera API2和OpenGL ES实现的Android相机应用，支持实时滤镜预览、拍照和录像功能。

## 主要功能

### 1. Camera API2支持
- 使用最新的Camera API2接口
- 支持前后摄像头切换
- 自动对焦和自动曝光
- 高质量的图像捕获

### 2. OpenGL ES渲染
- 使用OpenGL ES 2.0进行实时渲染
- 支持多种内置滤镜效果
- 实时预览滤镜效果
- 高性能GPU加速

### 3. 内置滤镜
- **无滤镜**: 原始相机画面
- **灰度**: 黑白效果
- **棕褐色**: 复古怀旧效果
- **反色**: 颜色反转效果
- **亮度调节**: 可调节画面亮度 (-1.0 到 1.0)
- **对比度调节**: 可调节画面对比度 (0.0 到 2.0)

### 4. 拍照功能
- 支持带滤镜效果的拍照
- 高分辨率图像输出 (4000x3000)
- JPEG格式保存
- 自动文件命名 (IMG_时间戳.jpg)

### 5. 录像功能
- 支持带滤镜效果的视频录制
- H.264编码，MP4格式
- 1080p分辨率，30fps
- 音频同步录制
- 自动文件命名 (VID_时间戳.mp4)

## 技术特性

### 架构设计
- **Camera2Manager**: 相机管理和控制
- **CameraRenderer**: OpenGL渲染器
- **FilteredPhotoCapture**: 滤镜拍照处理
- **FilteredVideoRecorder**: 滤镜视频录制
- **CameraGLSurfaceView**: 自定义OpenGL Surface View

### 着色器系统
- 顶点着色器处理顶点变换
- 片段着色器实现各种滤镜效果
- 支持实时参数调节
- 模块化滤镜设计，易于扩展

### 权限管理
- 自动请求必要权限
- 运行时权限检查
- 友好的权限提示

## 系统要求
- Android 5.0 (API 21) 及以上
- 支持Camera2 API的设备
- OpenGL ES 2.0支持
- 相机和麦克风权限

## 使用方法

1. **启动应用**: 首次启动会请求相机、麦克风和存储权限
2. **预览画面**: 应用会自动打开后置摄像头显示预览
3. **选择滤镜**: 在底部滤镜栏选择不同的滤镜效果
4. **调节参数**: 对于亮度和对比度滤镜，可以通过滑杆调节参数
5. **拍照**: 点击拍照按钮捕获当前滤镜效果的照片
6. **录像**: 点击录像按钮开始/停止视频录制
7. **切换相机**: 点击切换按钮在前后摄像头间切换

## 文件结构

```
app/src/main/
├── java/com/camera/filter/
│   ├── MainActivity.java              // 主界面Activity
│   ├── camera/
│   │   └── Camera2Manager.java        // 相机管理类
│   ├── opengl/
│   │   ├── CameraRenderer.java        // OpenGL渲染器
│   │   ├── ShaderUtil.java           // 着色器工具类
│   │   └── FilterType.java           // 滤镜类型枚举
│   ├── view/
│   │   └── CameraGLSurfaceView.java  // 自定义GLSurfaceView
│   └── capture/
│       ├── FilteredPhotoCapture.java  // 滤镜拍照
│       └── FilteredVideoRecorder.java // 滤镜录像
└── res/
    ├── layout/
    │   └── activity_main.xml          // 主界面布局
    ├── values/
    │   ├── strings.xml               // 字符串资源
    │   ├── colors.xml               // 颜色资源
    │   └── themes.xml               // 主题样式
    └── drawable/                     // 按钮样式资源
```

## 扩展功能

### 添加新滤镜
1. 在 `ShaderUtil.java` 中添加新的片段着色器代码
2. 在 `FilterType.java` 中添加新的枚举值
3. 滤镜会自动出现在界面中

### 自定义参数
1. 在着色器中定义uniform变量
2. 在 `CameraRenderer.java` 中添加参数设置方法
3. 在UI中添加相应的控制组件

## 注意事项

1. **设备兼容性**: 部分老设备可能不支持Camera API2的全部功能
2. **性能优化**: 复杂滤镜可能影响帧率，建议在高性能设备上测试
3. **存储权限**: Android 6.0以上需要动态申请存储权限
4. **文件管理**: 拍照和录像文件保存在应用的外部文件目录

## 开发说明

这个项目展示了如何结合Camera API2和OpenGL ES创建功能完整的相机应用。代码结构清晰，便于学习和扩展。所有核心功能都已实现，可以直接编译运行。

如需要添加更多高级功能，如人脸检测、美颜滤镜、实时贴纸等，可以基于现有架构进行扩展。