package com.marketing.generator.service;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.GenTaskResult;
import com.marketing.generator.mapper.GenTaskResultMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
public class ImageDownloadService {

    private final ImageStorageService imageStorageService;
    private final GenTaskResultMapper genTaskResultMapper;

    public ImageDownloadService(ImageStorageService imageStorageService,
                                GenTaskResultMapper genTaskResultMapper) {
        this.imageStorageService = imageStorageService;
        this.genTaskResultMapper = genTaskResultMapper;
    }

    @Async("imageTaskExecutor")
    public void downloadAndPersist(Long taskId, List<String> remoteUrls) {
        if (taskId == null || remoteUrls == null || remoteUrls.isEmpty()) {
            return;
        }
        try {
            List<String> localUrls = imageStorageService.downloadAndSave(taskId, remoteUrls);
            if (localUrls == null || localUrls.isEmpty()) {
                return;
            }
            updateImageRecord(taskId, localUrls);
            updateTextContent(taskId, remoteUrls, localUrls);
            log.info("任务[{}] 图片已本地化: {} 张", taskId, localUrls.size());
        } catch (Exception e) {
            log.error("任务[{}] 图片本地化失败", taskId, e);
        }
    }

    private void updateImageRecord(Long taskId, List<String> localUrls) {
        List<GenTaskResult> images = genTaskResultMapper.selectList(
                new LambdaQueryWrapper<GenTaskResult>()
                        .eq(GenTaskResult::getTaskId, taskId)
                        .eq(GenTaskResult::getResultType, "image")
                        .orderByAsc(GenTaskResult::getId));
        if (images == null || images.isEmpty()) {
            return;
        }
        GenTaskResult record = images.get(0);
        record.setImageUrls(JSONUtil.toJsonStr(localUrls));
        genTaskResultMapper.updateById(record);
    }

    private void updateTextContent(Long taskId, List<String> remoteUrls, List<String> localUrls) {
        List<GenTaskResult> texts = genTaskResultMapper.selectList(
                new LambdaQueryWrapper<GenTaskResult>()
                        .eq(GenTaskResult::getTaskId, taskId)
                        .eq(GenTaskResult::getResultType, "text")
                        .orderByAsc(GenTaskResult::getId));
        if (texts == null || texts.isEmpty()) {
            return;
        }
        int size = Math.min(remoteUrls.size(), localUrls.size());
        for (GenTaskResult text : texts) {
            String content = text.getContent();
            if (content == null || content.isEmpty()) {
                continue;
            }
            boolean changed = false;
            for (int i = 0; i < size; i++) {
                String remote = remoteUrls.get(i);
                String local = localUrls.get(i);
                if (remote != null && local != null && !remote.equals(local) && content.contains(remote)) {
                    content = content.replace(remote, local);
                    changed = true;
                }
            }
            if (changed) {
                text.setContent(content);
                genTaskResultMapper.updateById(text);
            }
        }
    }
}
