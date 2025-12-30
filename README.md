# SSH 服务器 - 基于 MINA SSHD 2.16.0

## 功能特点

✅ **密码认证** - 支持自定义用户名和密码验证
✅ **交互式 Shell** - 提供自定义命令响应，无需真实 SSH 环境
✅ **完整日志记录** - 在控制台打印所有握手消息和命令输入
✅ **模拟环境** - 自定义命令响应，不调用真实系统命令

## 项目结构

```
src/main/java/com/yzg/sst/mina2/
├── SshdServer.java          # 主SSH服务器类
└── MyInteractiveShell.java  # 自定义交互式Shell实现
```

## 支持的命令

| 命令 | 描述 | 示例输出 |
|------|------|----------|
| help | 显示帮助信息 | 列出所有可用命令 |
| pwd | 显示当前目录 | /root |
| ls | 列出目录内容 | 模拟文件列表 |
| echo | 显示文本 | echo Hello → Hello |
| date | 显示当前时间 | 模拟日期时间 |
| whoami | 显示当前用户 | root |
| uname | 显示系统信息 | Linux ssh-server... |
| exit/quit | 退出连接 | 再见! |

## 使用方法

### 1. 编译项目

```bash
mvn clean compile
```

### 2. 启动 SSH 服务器

```bash
# 方法1: 使用Java命令直接运行
java -cp "target/classes:$(mvn -q dependency:build-classpath -Dmdep.outputFile=/dev/stdout)" \
  com.yzg.sst.mina2.SshdServer root root 2222

# 方法2: 使用Maven (需要配置JAVA_HOME)
export JAVA_HOME=/path/to/jdk-17
mvn exec:java -Dexec.mainClass="com.yzg.sst.mina2.SshdServer" \
  -Dexec.args="root root 2222"
```

参数说明:
- `root` - 用户名
- `root` - 密码
- `2222` - 端口号

### 3. 连接测试

```bash
# 使用SSH客户端连接
ssh -o StrictHostKeyChecking=no -p 2222 root@localhost
# 输入密码: root

# 或使用测试脚本
./test-ssh.exp
```

## 日志输出示例

### 服务端启动
```
15:34:08.508 [main] INFO org.apache.sshd.common.io.DefaultIoServiceFactoryFactory -- No detected/configured IoServiceFactoryFactory; using Nio2ServiceFactoryFactory
15:34:08.524 [main] INFO com.yzg.sst.mina2.SshdServer -- SSH Server is running on port 2222
```

### 客户端连接握手
```
==============================================
           密码验证尝试
==============================================
用户名: root
密码: root
客户端地址: /[0:0:0:0:0:0:0:1]:58629
服务端版本: SSH-2.0-APACHE-SSHD-2.16.0
客户端版本: SSH-2.0-OpenSSH_10.0
验证结果: 成功
==============================================
           创建Shell通道
==============================================
通道类型: ChannelSession
```

### 命令执行
```
启动交互式Shell
收到命令: help
收到命令: pwd
收到命令: ls
收到命令: echo Hello World
收到命令: exit
```

## 技术实现

### 核心组件

1. **SshdServer.java**
   - 配置 SSH 服务器
   - 设置密码认证
   - 配置 Shell 工厂
   - 记录握手日志

2. **MyInteractiveShell.java**
   - 实现 Command 和 CommandLifecycle 接口
   - 处理用户输入
   - 自定义命令响应
   - 提供交互式提示符

### 关键配置

```java
// 设置端口和密钥
sshd.setPort(port);
sshd.setKeyPairProvider(new SimpleGeneratorHostKeyProvider(Paths.get("hostkey.ser")));

// 配置密码认证
sshd.setPasswordAuthenticator((username, password, session) -> {
    // 记录认证信息
    return su.equals(username) && sp.equals(password);
});

// 设置Shell工厂
sshd.setShellFactory(channel -> new MyInteractiveShell());
```

## 依赖

- Apache MINA SSHD 2.16.0
- Spring Boot 3.1.5
- SLF4J (日志)
- Java 17+

## 注意事项

1. **主机密钥**: 首次运行会自动生成 `hostkey.ser` 文件
2. **端口占用**: 确保端口 2222 未被占用
3. **Java版本**: 必须使用 Java 17 或更高版本
4. **跳过主机检查**: 客户端连接时使用 `-o StrictHostKeyChecking=no`

## 故障排除

### 问题1: Address already in use
```bash
lsof -ti:2222 | xargs kill -9
```

### 问题2: UnsupportedClassVersionError
确保使用 Java 17+ 版本编译和运行

### 问题3: 认证失败
检查用户名密码是否与启动参数一致
