package com.dsh.quizmate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 一条对话消息；images 为 base64(JPEG) 列表，非空时按多模态 content 发送。 */
public final class LlmMessage {
    public final String role;
    public final String text;
    public final List<String> images;

    public LlmMessage(String role, String text, List<String> images) {
        this.role = role;
        this.text = text == null ? "" : text;
        this.images = images == null ? Collections.<String>emptyList() : new ArrayList<>(images);
    }

    public static LlmMessage system(String t) { return new LlmMessage("system", t, null); }
    public static LlmMessage user(String t) { return new LlmMessage("user", t, null); }
    public static LlmMessage user(String t, List<String> imgs) { return new LlmMessage("user", t, imgs); }
}