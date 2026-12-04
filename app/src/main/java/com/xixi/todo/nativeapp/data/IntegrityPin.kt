package com.xixi.todo.nativeapp.data

/**
 * 安装包完整性锚点（照徒步小记）。
 *
 * 应用内更新 = 用网络上的一个文件替换正在运行的程序。三道闸缺一不可：
 *   ① HTTPS（GitHub / 镜像）
 *   ② 证书指纹：下载完读 APK 签名证书 SHA-256，必须等于本机这个包的指纹
 *   ③ 包名：必须还是本应用
 *
 * 指纹来源：apksigner verify --print-certs app-debug.apk
 * 更新签名密钥后必须同步改这里，否则应用内更新会拒绝安装（这是故意的）。
 */
object IntegrityPin {
    const val CERT_SHA256 = "9396fee4e13f3fd1f939d66820d0ca623187be62234fcfcc621577b63ccf8899"
}
