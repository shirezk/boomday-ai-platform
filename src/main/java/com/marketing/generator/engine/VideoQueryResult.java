package com.marketing.generator.engine;

public class VideoQueryResult {

    public static final String SUCCESS = "SUCCESS";
    public static final String FAILED = "FAILED";
    public static final String PENDING = "PENDING";

    private final String status;
    private final String videoUrl;
    private final String coverUrl;
    private final String errorMsg;

    public VideoQueryResult(String status, String videoUrl, String coverUrl, String errorMsg) {
        this.status = status;
        this.videoUrl = videoUrl;
        this.coverUrl = coverUrl;
        this.errorMsg = errorMsg;
    }

    public static VideoQueryResult success(String videoUrl, String coverUrl) {
        return new VideoQueryResult(SUCCESS, videoUrl, coverUrl, null);
    }

    public static VideoQueryResult failed(String errorMsg) {
        return new VideoQueryResult(FAILED, null, null, errorMsg);
    }

    public static VideoQueryResult pending() {
        return new VideoQueryResult(PENDING, null, null, null);
    }

    public String getStatus() {
        return status;
    }

    public String getVideoUrl() {
        return videoUrl;
    }

    public String getCoverUrl() {
        return coverUrl;
    }

    public String getErrorMsg() {
        return errorMsg;
    }

    public boolean isSuccess() {
        return SUCCESS.equals(status);
    }

    public boolean isFailed() {
        return FAILED.equals(status);
    }
}
