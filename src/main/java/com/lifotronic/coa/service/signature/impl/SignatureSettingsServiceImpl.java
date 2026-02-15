package com.lifotronic.coa.service.signature.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.lifotronic.coa.annotation.LogRecord;
import com.lifotronic.coa.common.exception.BusinessException;
import com.lifotronic.coa.entity.SignatureSettings;
import com.lifotronic.coa.mapper.signature.SignatureSettingsMapper;
import com.lifotronic.coa.service.signature.ISignatureSettingsService;
import com.lifotronic.coa.utils.report.SignatureImageUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.InetAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Base64;

@Slf4j
@Service
public class SignatureSettingsServiceImpl extends ServiceImpl<SignatureSettingsMapper, SignatureSettings> implements ISignatureSettingsService {

    private final SignatureSettingsMapper signatureSettingsMapper;
    private final RestTemplate restTemplate;

    @Value("${file.storage.signature-path}")
    private String signatureBasePath;

    @Value("${signature.third-party.get-multiple-images-bytes-url}")
    private String getMultipleImagesBytesUrl;

    public SignatureSettingsServiceImpl(SignatureSettingsMapper signatureSettingsMapper, RestTemplate restTemplate) {
        this.signatureSettingsMapper = signatureSettingsMapper;
        this.restTemplate = restTemplate;
    }

    /**
     * 获取签名设置
     */
    @Override
    public SignatureSettings getSettings() {
        SignatureSettings settings = signatureSettingsMapper.selectOne(new LambdaQueryWrapper<SignatureSettings>().last("limit 1"));
        if (settings == null) {
            settings = new SignatureSettings();
            settings.setCreatedAt(LocalDateTime.now());
            settings.setUpdatedAt(LocalDateTime.now());
            signatureSettingsMapper.insert(settings);
        }
        return settings;
    }

    /**
     * 更新检验员中文签名设置
     */
    @LogRecord(
            module = "signature-settings",
            type = "update",
            success = "成功更新INSPECTION签名配置，用户ID: {{#userId}}",
            fail = "更新INSPECTION签名配置失败，用户ID: {{#userId}}，{{#errorMsg}} ",
            bizNo = "INSPECTION-signature-settings"
    )
    @Override
    public SignatureSettings updateInspectionUser(String userId) {
        if (!StringUtils.hasText(userId)) {
            throw new BusinessException("检验员工号不能为空");
        }
        byte[] pngBytes = fetchSignaturePng(userId);
        String key = saveGlobalSignature("inspection", userId, pngBytes);
        log.info("检验员中文签名保存到本地: userId={}, key={}", userId, key);

        SignatureSettings settings = getSettings();
        SignatureSettings update = new SignatureSettings();
        update.setId(settings.getId());
        update.setInspectionUserId(userId);
        update.setInspectionSignatureKey(key);
        update.setUpdatedAt(LocalDateTime.now());
        signatureSettingsMapper.updateById(update);
        return getSettings();
    }

    /**
     * 更新检验员英文签名设置
     */
    @LogRecord(
            module = "signature-settings",
            type = "update",
            success = "成功上传英文INSPECTION签名",
            fail = "上传英文INSPECTION签名失败，{{#errorMsg}} ",
            bizNo = "INSPECTION-signature-settings-en"
    )
    @Override
    public SignatureSettings updateInspectionSignatureEn(byte[] pngBytes) {
        if (pngBytes == null || pngBytes.length == 0) {
            throw new BusinessException("英文检验员签名图片不能为空");
        }
        SignatureSettings settings = getSettings();
        if (settings == null || !StringUtils.hasText(settings.getInspectionUserId())) {
            throw new BusinessException("请先配置检验员工号");
        }
        String userId = settings.getInspectionUserId().trim();
        String key = saveGlobalSignature("inspection_en", userId, pngBytes);
        log.info("检验员英文签名保存到本地: userId={}, key={}", userId, key);

        SignatureSettings update = new SignatureSettings();
        update.setId(settings.getId());
        update.setInspectionSignatureKeyEn(key);
        update.setUpdatedAt(LocalDateTime.now());
        signatureSettingsMapper.updateById(update);
        return getSettings();
    }

    /**
     * 更新审核员英文签名设置
     */
    @LogRecord(
            module = "signature-settings",
            type = "update",
            success = "成功上传英文AUDIT签名",
            fail = "上传英文AUDIT签名失败，{{#errorMsg}} ",
            bizNo = "AUDIT-signature-settings-en"
    )
    @Override
    public SignatureSettings updateAuditSignatureEn(byte[] pngBytes) {
        if (pngBytes == null || pngBytes.length == 0) {
            throw new BusinessException("英文审核签名图片不能为空");
        }
        SignatureSettings settings = getSettings();
        if (settings == null || !StringUtils.hasText(settings.getAuditUserId())) {
            throw new BusinessException("请先配置审核员工号");
        }
        String userId = settings.getAuditUserId().trim();
        String key = saveGlobalSignature("audit_en", userId, pngBytes);
        log.info("审核员英文签名保存到本地: userId={}, key={}", userId, key);

        SignatureSettings update = new SignatureSettings();
        update.setId(settings.getId());
        update.setAuditSignatureKeyEn(key);
        update.setUpdatedAt(LocalDateTime.now());
        signatureSettingsMapper.updateById(update);
        return getSettings();
    }

    /**
     * 更新审核员中文签名设置
     */
    @LogRecord(
            module = "signature-settings",
            type = "update",
            success = "成功更新AUDIT签名配置，用户ID: {{#userId}}",
            fail = "更新AUDIT签名配置失败，用户ID: {{#userId}}，{{#errorMsg}} ",
            bizNo = "AUDIT-signature-settings"
    )
    @Override
    public SignatureSettings updateAuditUser(String userId) {
        if (!StringUtils.hasText(userId)) {
            throw new BusinessException("审核员工号不能为空");
        }
        // 获取签名图片
        byte[] pngBytes = fetchSignaturePng(userId);
        // 保存签名图片
        String key = saveGlobalSignature("audit", userId, pngBytes);
        log.info("审核员中文签名保存到本地: userId={}, key={}", userId, key);

        // 更新数据库
        SignatureSettings settings = getSettings();
        SignatureSettings update = new SignatureSettings();
        update.setId(settings.getId());
        update.setAuditUserId(userId);
        update.setAuditSignatureKey(key);
        update.setUpdatedAt(LocalDateTime.now());
        signatureSettingsMapper.updateById(update);
        return getSettings();
    }

    /**
     * 获取签名图片
     */
    private byte[] fetchSignaturePng(String userId) {
        long startNs = System.nanoTime();
        // 构建签名接口URL
        String url = UriComponentsBuilder.fromHttpUrl(getMultipleImagesBytesUrl)
                .queryParam("userIds", userId)
                .toUriString();

        // 调用签名接口获取签名图片
        log.info("获取签名开始: userId={}", userId);
        log.info("获取签名请求URL: userId={}, url={}", userId, url);
        try {
            String host = URI.create(url).getHost();
            if (StringUtils.hasText(host)) {
                String resolvedIps = Arrays.stream(InetAddress.getAllByName(host))
                        .map(InetAddress::getHostAddress)
                        .distinct()
                        .reduce((a, b) -> a + "," + b)
                        .orElse("");
                log.info("签名域名解析: userId={}, host={}, ips={}", userId, host, resolvedIps);
            }
        } catch (Exception e) {
            log.warn("签名域名解析失败: userId={}, url={}", userId, url, e);
        }
        String resp;
        try {
            resp = restTemplate.getForObject(url, String.class);
        } catch (ResourceAccessException e) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.error("获取签名接口网络超时/不可达: userId={}, costMs={}", userId, costMs, e);
            throw new BusinessException("签名系统连接超时，请稍后重试");
        } catch (Exception e) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.error("获取签名接口调用失败: userId={}, costMs={}", userId, costMs, e);
            throw e;
        }
        if (!StringUtils.hasText(resp)) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.warn("获取签名失败: userId={}, 响应为空, costMs={}", userId, costMs);
            throw new BusinessException("获取签名失败：响应为空");
        }

        // 解析响应
        JSONObject root;
        try {
            root = JSON.parseObject(resp);
        } catch (Exception e) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.error("解析签名接口响应失败: userId={}, respLen={}, costMs={}", userId, resp.length(), costMs, e);
            throw new BusinessException("获取签名失败：响应解析失败");
        }

        // 检查响应状态
        String code = root.getString("code");
        if (!"200".equals(code)) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.warn("获取签名失败: userId={}, code={}, message={}, costMs={}", userId, code, root.getString("message"), costMs);
            throw new BusinessException("获取签名失败：" + root.getString("message"));
        }

        // 获取签名数据
        JSONArray data = root.getJSONArray("data");
        if (data == null || data.isEmpty()) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.warn("未获取到签名: userId={}, data为空, costMs={}", userId, costMs);
            throw new BusinessException("未获取到签名，请先在签名系统录入签名");
        }

        // 解析签名数据
        String imageData = null;
        for (int i = 0; i < data.size(); i++) {
            JSONObject item = data.getJSONObject(i);
            if (item == null) continue;
            if (!userId.equals(item.getString("userId"))) continue;
            String tmp = item.getString("imageData");
            if (StringUtils.hasText(tmp)) {
                imageData = tmp;
                break;
            }
        }

        // 检查签名数据
        if (!StringUtils.hasText(imageData)) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.warn("未获取到签名: userId={}, imageData为空, costMs={}", userId, costMs);
            throw new BusinessException("未获取到签名，请先在签名系统录入签名");
        }

        // 处理Base64数据
        imageData = imageData.trim();
        if (imageData.startsWith("data:image")) {
            int idx = imageData.indexOf("base64,");
            if (idx >= 0) {
                imageData = imageData.substring(idx + "base64,".length());
            }
        }
        imageData = imageData.replace("\n", "").replace("\r", "");

        // Base64解码
        try {
            byte[] bytes = Base64.getDecoder().decode(imageData);
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.info("获取签名成功: userId={}, bytesLen={}, costMs={}", userId, bytes.length, costMs);
            return bytes;
        } catch (Exception e) {
            long costMs = (System.nanoTime() - startNs) / 1_000_000;
            log.warn("签名图片Base64解码失败: userId={}, imageDataLen={}, costMs={}", userId, imageData.length(), costMs, e);
            throw new BusinessException("签名图片Base64解码失败");
        }
    }

    /**
     * 保存签名图片 
     */
    private String saveGlobalSignature(String role, String userId, byte[] pngBytes) {
        // 生成签名图片的相对路径
        String relativeKey = Paths.get(role + "_" + userId + ".png").toString();
        // 生成签名图片的完整路径
        Path fullPath = Paths.get(signatureBasePath, relativeKey);
        try {
            // 仅支持透明底PNG或白底PNG：保存前先做去白边裁剪，避免报告里签名大小不一致
            byte[] processedPngBytes = SignatureImageUtils.processSignaturePngBytes(pngBytes);
            log.info("裁剪图片成功");
            Files.createDirectories(fullPath.getParent());
            Files.write(fullPath, processedPngBytes);
            log.info("保存签名图片成功: {}", fullPath);
            return relativeKey;
        } catch (Exception e) {
            log.error("保存签名图片失败: {}", fullPath, e);
            throw new BusinessException("保存签名图片失败");
        }
    }
}
