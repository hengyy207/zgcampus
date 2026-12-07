package com.zgcampus.common;

/**
 * 举报理由枚举
 *
 * 为什么用枚举而不是让前端直接传中文：
 * 1. 中文文案会变（"色情低俗"以后可能改成"低俗内容"），存进数据库就固化了，改文案要刷数据
 * 2. 枚举名是稳定的"代码"，前端负责把 label 渲染成下拉选项，后端负责翻译回中文给后台看
 * 3. 非法值可以在入口处拦住，数据库里不会出现脏数据
 */
public enum ReportReason {

    SPAM("垃圾广告"),
    ABUSE("辱骂攻击"),
    PORN("色情低俗"),
    ILLEGAL("违法违规"),
    OTHER("其他");

    private final String label;

    ReportReason(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 按枚举名解析，非法值返回 null（由调用方决定报什么错）
     * 用 equalsIgnoreCase 是为了容忍前端传 "spam" 这种大小写不一致
     */
    public static ReportReason of(String name) {
        if (name == null) {
            return null;
        }
        String trimmed = name.trim();
        for (ReportReason reason : values()) {
            if (reason.name().equalsIgnoreCase(trimmed)) {
                return reason;
            }
        }
        return null;
    }

    /** 枚举名 → 中文文案；解析不出来就把原始值原样返回，避免后台页面显示空白 */
    public static String labelOf(String name) {
        ReportReason reason = of(name);
        return reason == null ? name : reason.getLabel();
    }
}
