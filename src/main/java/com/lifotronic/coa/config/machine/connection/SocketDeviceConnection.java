package com.lifotronic.coa.config.machine.connection;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lifotronic.coa.config.machine.model.ConnectionMode;
import com.lifotronic.coa.config.machine.model.ConnectionStatus;
import com.lifotronic.coa.config.machine.model.DeviceMachineConfig;
import com.lifotronic.coa.service.Column.impl.DeviceDataServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@RequiredArgsConstructor
public class SocketDeviceConnection implements DeviceConnection {

    private final DeviceMachineConfig machine;
    private final DeviceDataServiceImpl deviceDataService;
    private final ObjectMapper objectMapper;

    private final boolean retryEnabled;
    private final Duration retryDelay;

    /**
     * 连接超时：控制 connect() 最多等待多久。
     */
    private final Duration connectTimeout;

    /**
     * Socket 读超时，用于让 read() 定期返回，便于检测连接空闲情况。
     */
    private final Duration readTimeout;

    /**
     * 长时间未收到任何数据时，主动断开并触发重连（避免空闲连接被网络设备回收后一直挂着）。
     */
    private final Duration idleReconnect;

    private final AtomicReference<ConnectionStatus> status = new AtomicReference<>(ConnectionStatus.DISCONNECTED);

    private static final int READ_BUFFER_SIZE = 8192;
    private static final int MAX_ACCUMULATED_CHARS = 2_000_000;
    private static final int MAX_QUEUE_SIZE = 2000;

    private volatile boolean running = false;
    private volatile Socket socket;
    private Thread worker;
    private Thread consumer;

    // 添加：最后发送时间记录
    private volatile long lastPeriodicMessageTime = 0;
    private static final long PERIODIC_MESSAGE_INTERVAL = 20 * 60 * 1000; // 20分钟，单位毫秒

    private final BlockingQueue<String> messageQueue = new ArrayBlockingQueue<>(MAX_QUEUE_SIZE);

    /**
     * 连接
     */
    @Override
    public synchronized void connect() {
        if (running) {
            return;
        }
        running = true;
        worker = new Thread(this::runLoop, "socket-device-" + machine.getId());
        worker.setDaemon(true);
        worker.start();

        consumer = new Thread(this::consumeLoop, "socket-device-consumer-" + machine.getId());
        consumer.setDaemon(true);
        consumer.start();
    }

    /**
     * 断开连接
     */
    @Override
    public synchronized void disconnect() {
        if(!running){
            return;
        }
        running = false;
        status.set(ConnectionStatus.DISCONNECTED);

        // 关闭socket连接
        closeSocketQuietly();

        // 中断线程
        if (worker != null) {
            worker.interrupt();
        }

        // 等待消费线程处理完
        if (consumer != null) {
            try {
                // 等待最多10秒
                consumer.join(10000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                // 中断等待，直接中断线程
                consumer.interrupt();
            }
        }
        log.info("设备连接已断开: id={}, name={}, 队列剩余={}", machine.getId(), machine.getName(), messageQueue.size());
    }

    /**
     * 获取连接状态
     */
    @Override
    public ConnectionStatus getStatus() {
        Socket s = this.socket;
        if (s != null && s.isConnected() && !s.isClosed()) {
            status.set(ConnectionStatus.CONNECTED);
        } else {
            status.set(ConnectionStatus.DISCONNECTED);
        }
        return status.get();
    }

    /**
     * 获取连接的方式
     */
    @Override
    public ConnectionMode getMode() {
        return ConnectionMode.SOCKET;
    }

    // 不断连接socket
    private void runLoop() {
        while (running) {
            try {
                connectSocketOnce();
                status.set(ConnectionStatus.CONNECTED);

                // 连接成功时重置发送时间
                lastPeriodicMessageTime = System.currentTimeMillis();

                readMessages();
            } catch (Exception e) {
                status.set(ConnectionStatus.DISCONNECTED);
                if (!running) {
                    break;
                }
                if (!retryEnabled) {
                    log.warn(
                            "Socket连接失败，已关闭自动重试. id={}, name={}, target={}:{}, ex={}, err={}",
                            machine.getId(),
                            machine.getName(),
                            machine.getHost(),
                            machine.getPort(),
                            e.getClass().getSimpleName(),
                            e.getMessage()
                    );
                    closeSocketQuietly();
                    break;
                }

                String err = e.getMessage();
                String ex = e.getClass().getSimpleName();
                closeSocketQuietly();

                if ("IDLE_TIMEOUT".equalsIgnoreCase(err)) {
                    log.info(
                            "Socket连接空闲超过阈值，主动刷新连接. id={}, name={}, target={}:{}",
                            machine.getId(),
                            machine.getName(),
                            machine.getHost(),
                            machine.getPort()
                    );
                    continue;
                }
                if ("EOF".equalsIgnoreCase(err)) {
                    log.warn(
                            "Socket连接被设备端关闭(EOF)，{}秒后重试. id={}, name={}, target={}:{}",
                            retryDelay.toSeconds(),
                            machine.getId(),
                            machine.getName(),
                            machine.getHost(),
                            machine.getPort()
                    );
                    sleepQuietly(retryDelay);
                    continue;
                }

                log.warn(
                        "Socket连接失败，{}秒后重试. id={}, name={}, target={}:{}, ex={}, err={}",
                        retryDelay.toSeconds(),
                        machine.getId(),
                        machine.getName(),
                        machine.getHost(),
                        machine.getPort(),
                        ex,
                        err
                );
                sleepQuietly(retryDelay);
            }
        }
    }

    // 连接socket
    private void connectSocketOnce() throws IOException {
        closeSocketQuietly();

        Socket s = new Socket();
        s.setKeepAlive(true);
        // 读超时：避免 read() 永久阻塞，便于做空闲检测和自动重连
        if (readTimeout != null && !readTimeout.isZero() && !readTimeout.isNegative()) {
            s.setSoTimeout((int) Math.min(Integer.MAX_VALUE, readTimeout.toMillis()));
        }
        // 设置连接超时的毫秒数
        int connectTimeoutMillis = 5000;
        if (connectTimeout != null && !connectTimeout.isZero() && !connectTimeout.isNegative()) {
            connectTimeoutMillis = (int) Math.min(Integer.MAX_VALUE, connectTimeout.toMillis());
        }
        s.connect(new InetSocketAddress(machine.getHost(), machine.getPort()), connectTimeoutMillis);
        this.socket = s;
        log.info("Socket连接成功: id={}, name={}, {}:{}", machine.getId(), machine.getName(), machine.getHost(), machine.getPort());
    }

    // 读取发送过来的消息
    private void readMessages() throws IOException {
        Socket s = this.socket;
        if (s == null) {
            return;
        }

        StringBuilder accumulated = new StringBuilder();
        // 记录最近一次成功收到数据的时间（用于空闲超时主动重连）
        long lastReceivedAtMillis = System.currentTimeMillis();
        try (BufferedInputStream in = new BufferedInputStream(s.getInputStream())) {
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                char[] buf = new char[READ_BUFFER_SIZE];
                while (running) {
                    int n;
                    try {
                        n = reader.read(buf);
                    } catch (SocketTimeoutException timeout) {
                        // 检查是否需要发送周期消息
                        checkAndSendPeriodicMessage();

                        // 读超时定期"醒来"做空闲检测。
                        // 若空闲超过阈值，则主动断开，让外层 runLoop 走重连。
                        if (idleReconnect != null && !idleReconnect.isZero() && !idleReconnect.isNegative()) {
                            long idleMillis = System.currentTimeMillis() - lastReceivedAtMillis;
                            if (idleMillis >= idleReconnect.toMillis()) {
                                throw new IOException("IDLE_TIMEOUT");
                            }
                        }
                        continue;
                    }
                    if (n < 0) {
                        throw new IOException("EOF");
                    }
                    lastReceivedAtMillis = System.currentTimeMillis();

                    accumulated.append(buf, 0, n);
                    if (accumulated.length() > MAX_ACCUMULATED_CHARS) {
                        accumulated.setLength(0);
                    }

                    // 提取并入队json消息
                    extractAndQueueMessages(accumulated);
                }
            }
        }
    }

    // 提取并入队json消息
    private void extractAndQueueMessages(StringBuilder accumulated){
        while (running) {
            String json = extractNextJsonObject(accumulated);
            if (json == null) {
                break;
            }
            try{
                // 保证消息不丢失，无限等待直到入队成功
                messageQueue.put(json);
            } catch (InterruptedException e){
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    // 检查并发送周期消息
    private void checkAndSendPeriodicMessage() {
        long now = System.currentTimeMillis();
        if (now - lastPeriodicMessageTime >= PERIODIC_MESSAGE_INTERVAL) {
            sendPeriodicMessage();
            lastPeriodicMessageTime = now;
        }
    }

    // 发送周期消息
    private void sendPeriodicMessage() {
        Socket s = this.socket;
        if (s != null && s.isConnected() && !s.isClosed()) {
            try {
                OutputStream out = s.getOutputStream();
                // 发送换行符
                out.write('\n');
                out.flush();
                log.info("发送周期消息: id={}, name={}, 时间={}",
                        machine.getId(), machine.getName(), new Date());
            } catch (IOException e) {
                log.warn("周期消息发送失败: id={}, err={}", machine.getId(), e.getMessage());
            }
        }
    }

    // 消费队列中的消息
    private void consumeLoop() {
        while (running) {
            try {
                String json = messageQueue.poll(1, TimeUnit.SECONDS);
                if (json == null) {
                    continue;
                }
                handleJson(json);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.warn("Socket消费线程处理失败: id={}, err={}", machine.getId(), e.getMessage(), e);
            }
        }

        // 清理剩余消息
        processRemainingMessages();
    }

    // 处理剩余消息
    private void processRemainingMessages() {
        int remaining = messageQueue.size();
        if(remaining > 0){
            log.info("处理剩余消息: id={}, count={}", machine.getId(), remaining);
            int processed = 0;
            int failed = 0;

            while (!messageQueue.isEmpty()) {
                String json = messageQueue.poll();
                if (json == null) {
                    break;
                }

                try {
                    handleJson(json);
                    processed++;
                } catch (Exception e) {
                    failed++;
                    log.warn("最后处理失败（消息将丢失）: id={}, err={}", machine.getId(), e.getMessage(), e);
                }
            }
            log.info("剩余消息处理完成： id={}, 处理成功={}, 处理失败={}", machine.getId(), processed, failed);
        }
    }

    // 处理json数据
    private void handleJson(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            String mode = root.path("device_data").path("mode").asText("");

            String topic;
            if (mode == null || mode.isBlank()) {
                topic = "glycation";
            } else if ("thalassemia".equalsIgnoreCase(mode)) {
                topic = "thalassemia";
            } else if ("glycation".equalsIgnoreCase(mode)) {
                topic = "glycation";
            } else {
                topic = "glycation";
            }

            if (log.isDebugEnabled()) {
                int len = json == null ? 0 : json.length();
                log.debug("Socket收到消息: id={}, topic={}, payloadLen={}", machine.getId(), topic, len);
            }

            deviceDataService.processDeviceData(json, topic);
        } catch (Exception e) {
            int len = json == null ? 0 : json.length();
            log.warn("Socket的JSON数据处理失败: id={}, payloadLen={}, err={}", machine.getId(), len, e.getMessage(), e);
        }
    }

    // 获取花括号中的json数据
    private String extractNextJsonObject(StringBuilder sb) {
        int start = indexOfChar(sb, '{');
        if (start < 0) {
            if (sb.length() > 1024) {
                sb.setLength(0);
            }
            return null;
        }
        if (start > 0) {
            sb.delete(0, start);
        }

        int depth = 0;
        boolean inString = false;
        boolean escape = false;

        for (int i = 0; i < sb.length(); i++) {
            char c = sb.charAt(i);

            if (escape) {
                escape = false;
                continue;
            }
            if (c == '\\' && inString) {
                escape = true;
                continue;
            }
            if (c == '"') {
                inString = !inString;
                continue;
            }

            if (inString) {
                continue;
            }

            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    String json = sb.substring(0, i + 1);
                    sb.delete(0, i + 1);
                    return json;
                }
            }
        }

        return null;
    }

    // 查找{的位置
    private int indexOfChar(StringBuilder sb, char target) {
        for (int i = 0; i < sb.length(); i++) {
            if (sb.charAt(i) == target) {
                return i;
            }
        }
        return -1;
    }

    // 关闭socket连接
    private synchronized void closeSocketQuietly() {
        Socket s = this.socket;
        this.socket = null;
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void sleepQuietly(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}