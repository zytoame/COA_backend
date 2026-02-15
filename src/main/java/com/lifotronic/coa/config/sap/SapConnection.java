package com.lifotronic.coa.config.sap;

import com.sap.conn.jco.*;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnBean(name = "sapDestination")
public class SapConnection {
    @Getter
    private final JCoDestination destination;
    private volatile JCoRepository repository;

    @Value("${sap.eager-init:false}")
    private boolean eagerInit;

    /**
     * 初始化 SAP 连接 和 仓库.
     */
    @PostConstruct
    public void init() {
        if (!eagerInit) {
            return;
        }
        try {
            this.repository = destination.getRepository();
            log.info("SAP 仓库 初始化 成功.");
        } catch (JCoException e) {
            log.error("SAP 仓库 初始化失败.", e);
            this.repository = null;
        }
    }

    /**
     * 清理 SAP 连接 资源.
     */
    @PreDestroy
    public void cleanup() {
        // 添加清理逻辑（如果需要）
        log.info("SAP 连接 清理.");
    }

    /**
     * 获取 SAP 函数.
     */
    public JCoFunction getFunction(String functionName) throws JCoException {
        JCoRepository repo = ensureRepository();
        JCoFunction function = repo.getFunction(functionName);
        if (function == null) {
            throw new RuntimeException("方法： " + functionName + " 没有在 SAP 中找到.");
        }
        return function;
    }

    // 确保 JCoRepository 已初始化
    private JCoRepository ensureRepository() throws JCoException {
        JCoRepository repo = this.repository;
        if (repo != null) {
            return repo;
        }

        synchronized (this) {
            repo = this.repository;
            if (repo == null) {
                repo = destination.getRepository();
                this.repository = repo;
            }
            return repo;
        }
    }
}
