package com.camera.filter.opengl;

public enum FilterType {
    NONE("无滤镜", ShaderUtil.FRAGMENT_SHADER_BASE),
    GRAYSCALE("灰度", ShaderUtil.FRAGMENT_SHADER_GRAYSCALE),
    SEPIA("棕褐色", ShaderUtil.FRAGMENT_SHADER_SEPIA),
    INVERT("反色", ShaderUtil.FRAGMENT_SHADER_INVERT),
    BRIGHTNESS("亮度", ShaderUtil.FRAGMENT_SHADER_BRIGHTNESS),
    CONTRAST("对比度", ShaderUtil.FRAGMENT_SHADER_CONTRAST);
    
    private final String name;
    private final String fragmentShader;
    
    FilterType(String name, String fragmentShader) {
        this.name = name;
        this.fragmentShader = fragmentShader;
    }
    
    public String getName() {
        return name;
    }
    
    public String getFragmentShader() {
        return fragmentShader;
    }
    
    public static FilterType[] getAvailableFilters() {
        return values();
    }
}