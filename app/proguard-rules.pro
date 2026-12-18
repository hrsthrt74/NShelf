# ML Kit 从清单读取注册器类名，Firebase 随后通过反射调用公开无参构造函数。
# firebase-components 16.1.0 自带规则只保留类，R8 仍会移除这些构造函数，
# 导致 BarcodeScanning.getClient() 找不到已注册的扫码组件。
-keep class com.google.mlkit.** implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}
