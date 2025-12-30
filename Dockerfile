#下载maven与java的镜像
FROM amd64/openjdk:8-oracle
VOLUME /tmp

WORKDIR /root
#指定对外端口号
COPY ./target/spring-boot-admin.jar app.jar

#定义时区参数
ENV TZ=Asia/Shanghai

#设置时区
RUN ln -snf /usr/share/zoneinfo/$TZ /etc/localtime && echo '$TZ' > /etc/timezone
ENV JAVA_OPTS="-Xms2048m -Xmx2048m -Xmn1224m -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/tmp/heapdump.hprof -Dfile.encoding=utf-8"

RUN mkdir /root/config
#启动java程序
ENTRYPOINT java $JAVA_OPTS -jar app.jar