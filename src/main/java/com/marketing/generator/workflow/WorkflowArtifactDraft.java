package com.marketing.generator.workflow;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 步骤产出的产物草稿，由引擎统一落库并推送事件。
 */
@Data
public class WorkflowArtifactDraft {

    private String type;
    private String title;
    private String content;
    private String url;
    private String coverUrl;
    private String mimeType;
    private Map<String, Object> meta = new LinkedHashMap<>();

    public static WorkflowArtifactDraft text(String title, String content) {
        WorkflowArtifactDraft draft = new WorkflowArtifactDraft();
        draft.setType("text");
        draft.setTitle(title);
        draft.setContent(content);
        draft.setMimeType("text/markdown");
        return draft;
    }

    public static WorkflowArtifactDraft image(String title, String url) {
        WorkflowArtifactDraft draft = new WorkflowArtifactDraft();
        draft.setType("image");
        draft.setTitle(title);
        draft.setUrl(url);
        draft.setMimeType("image/*");
        return draft;
    }

    public static WorkflowArtifactDraft video(String title, String url, String coverUrl) {
        WorkflowArtifactDraft draft = new WorkflowArtifactDraft();
        draft.setType("video");
        draft.setTitle(title);
        draft.setUrl(url);
        draft.setCoverUrl(coverUrl);
        draft.setMimeType("video/mp4");
        return draft;
    }

    public static WorkflowArtifactDraft audio(String title, String url) {
        WorkflowArtifactDraft draft = new WorkflowArtifactDraft();
        draft.setType("audio");
        draft.setTitle(title);
        draft.setUrl(url);
        draft.setMimeType("audio/mpeg");
        return draft;
    }

    public static WorkflowArtifactDraft draft(String title, String content, Map<String, Object> meta) {
        WorkflowArtifactDraft draft = new WorkflowArtifactDraft();
        draft.setType("publish_draft");
        draft.setTitle(title);
        draft.setContent(content);
        draft.setMeta(meta);
        return draft;
    }
}
