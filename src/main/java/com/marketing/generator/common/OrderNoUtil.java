package com.marketing.generator.common;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 订单号生成器: CR + yyyyMMddHHmmss + 4位随机数
 */
public final class OrderNoUtil {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private OrderNoUtil() {
    }

    public static String generate() {
        String ts = LocalDateTime.now().format(FMT);
        int rand = ThreadLocalRandom.current().nextInt(1000, 10000);
        return "CR" + ts + rand;
    }
}
