package com.lifotronic.coa.config.sap;

import com.sap.conn.jco.JCoDestination;
import com.sap.conn.jco.JCoDestinationManager;
import com.sap.conn.jco.JCoException;
import com.sap.conn.jco.ext.DestinationDataEventListener;
import com.sap.conn.jco.ext.DestinationDataProvider;
import com.sap.conn.jco.ext.Environment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Properties;

@Slf4j
@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(name = "sap.enabled", havingValue = "true")
public class SapConfig {
    private final SapProperties sapProperties;
    private static volatile boolean DESTINATION_PROVIDER_REGISTERED = false;

    /**
     * 配置 SAP 目的地.
     */
    @Bean(name = "sapDestination")
    public JCoDestination sapDestination() {
        String destinationName = "EPR_PROD_" + sapProperties.getClient();

        registerDestinationProviderIfNecessary(destinationName);

//        Properties props = new Properties();
//        props.setProperty(DestinationDataProvider.JCO_ASHOST, sapProperties.getAshost()); // 应用服务器主机
//        props.setProperty(DestinationDataProvider.JCO_SYSNR, sapProperties.getSysnr());   // 系统编号
//        props.setProperty(DestinationDataProvider.JCO_CLIENT, sapProperties.getClient()); // 集团
//        props.setProperty(DestinationDataProvider.JCO_USER, sapProperties.getUser());     // 用户名
//        props.setProperty(DestinationDataProvider.JCO_PASSWD, sapProperties.getPasswd()); // 密码
//        props.setProperty(DestinationDataProvider.JCO_PEAK_LIMIT, "10");                  // 最大连接数
//        props.setProperty(DestinationDataProvider.JCO_EXPIRATION_TIME, "10000");
//        props.setProperty(DestinationDataProvider.JCO_EXPIRATION_PERIOD, "10000");

        try {
            // 测试连接
            JCoDestination destination = JCoDestinationManager.getDestination(destinationName);

            log.info("连接 SAP，目的地名称: {}", destination.getDestinationName());
            return destination;
        } catch (JCoException e) {
            log.error("连接 SAP 失败: {}", e.getMessage());
            throw new RuntimeException(e);
        }
    }

    /**
     * 注册目的地提供程序（如果尚未注册）.
     */
    private void registerDestinationProviderIfNecessary(String destinationName) {
        // 检查是否已经注册
        if (DESTINATION_PROVIDER_REGISTERED) {
            return;
        }

        // 双重检查锁定
        synchronized (SapConfig.class) {
            if (DESTINATION_PROVIDER_REGISTERED) {
                return;
            }

            try {
                // 注册自定义的目的地数据提供程序
                Environment.registerDestinationDataProvider(new InMemoryDestinationDataProvider(destinationName, sapProperties));
                DESTINATION_PROVIDER_REGISTERED = true;
            } catch (IllegalStateException e) {
                DESTINATION_PROVIDER_REGISTERED = true;
            }
        }
    }

    /**
     * 内存中的目的地数据提供程序实现.
     */
    private static final class InMemoryDestinationDataProvider implements DestinationDataProvider {
        private final String destinationName;
        private final SapProperties sapProperties;

        private InMemoryDestinationDataProvider(String destinationName, SapProperties sapProperties) {
            this.destinationName = destinationName;
            this.sapProperties = sapProperties;
        }

        //  获取目的地属性.
        @Override
        public Properties getDestinationProperties(String destinationName) {
            if (!this.destinationName.equals(destinationName)) {
                return null;
            }

            Properties props = new Properties();
            props.setProperty(DestinationDataProvider.JCO_ASHOST, sapProperties.getAshost());
            props.setProperty(DestinationDataProvider.JCO_SYSNR, sapProperties.getSysnr());
            props.setProperty(DestinationDataProvider.JCO_CLIENT, sapProperties.getClient());
            props.setProperty(DestinationDataProvider.JCO_USER, sapProperties.getUser());
            props.setProperty(DestinationDataProvider.JCO_PASSWD, sapProperties.getPasswd());

            props.setProperty(DestinationDataProvider.JCO_POOL_CAPACITY, "3");
            props.setProperty(DestinationDataProvider.JCO_PEAK_LIMIT, "10");
            return props;
        }

        // 设置目的地数据事件监听器（未实现）.
        @Override
        public void setDestinationDataEventListener(DestinationDataEventListener listener) {
        }

        // 指示是否支持事件（不支持）.
        @Override
        public boolean supportsEvents() {
            return false;
        }
    }
}
