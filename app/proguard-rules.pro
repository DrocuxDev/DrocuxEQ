# Keep persisted enum names intact when R8 minifies release builds
-keepclassmembers enum com.auraeq.dsp.audio.model.ProcessingMode {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers enum com.auraeq.dsp.audio.model.VisualizerStyle {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers enum com.auraeq.dsp.audio.model.VisualizerPalette {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
