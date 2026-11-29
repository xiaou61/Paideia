package io.github.xiaou61.account.internal.home;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import io.github.xiaou61.platform.BizException;
import io.github.xiaou61.platform.ErrorCode;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 首页布局用例。布局是"每用户一份的界面配置"，不属于任何权限判定。
 *
 * <p>服务端**只做透明存取**：把前端提交的任意 JSON 存进 TEXT 列，读回时原样返回。
 * 字段结构（版块顺序/显隐、快捷入口排序/自定义链接）由前端拥有，这样以后加字段不用改表、
 * 也不用改后端。没有行时返回一个最小默认 `{ "version": 1 }`，前端据此退回内置默认布局。
 *
 * <p>JSON 用 Boot 4 自带的 Jackson 3（`tools.jackson.*`）与本模块其它处（`OAuthHttp`）一致；
 * 容器不暴露该 ObjectMapper Bean，故自建一份。
 */
@Service
public class HomeLayoutService {

    /**
     * 布局 JSON 的序列化字节上限（2026-11-29 修）。
     *
     * <p>`layout_json` 是 MySQL `TEXT`，上限 64KB（65535 字节）。请求体不受 multipart 的
     * `max-request-size` 约束，所以超长 JSON 会一路写到列上：严格模式抛异常 500，非严格模式
     * 静默截断成半截 JSON —— 之后 {@link #parse} 解析失败退回默认布局，用户的布局就"自己没了"。
     * 这里提前按字节判定（UTF-8，中文一个字 3 字节），留 4KB 余量给列与协议的差异。
     */
    private static final int MAX_LAYOUT_BYTES = 64 * 1024 - 4 * 1024;

    private final HomeLayoutMapper mapper;

    /** 自建 ObjectMapper：Boot 4 组合里容器不暴露该 Bean（与 OAuthHttp 同口径）。 */
    private static final ObjectMapper JSON = new ObjectMapper();

    HomeLayoutService(HomeLayoutMapper mapper) {
        this.mapper = mapper;
    }

    public JsonNode get(long userId) {
        return mapper.findJson(userId).map(this::parse).orElseGet(this::defaultLayout);
    }

    @Transactional
    public JsonNode save(long userId, JsonNode layout) {
        JsonNode node = layout == null ? defaultLayout() : layout;
        // 只接受对象：数组/字符串/数字存进去，前端读回来 `layout.blocks` 就是 undefined，
        // 与"没有布局"难以区分，出问题时无从排查。
        if (!node.isObject()) {
            throw new BizException(ErrorCode.INVALID_ARGUMENT, "布局必须是一个 JSON 对象");
        }
        String json = node.toString();
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_LAYOUT_BYTES) {
            throw new BizException(ErrorCode.INVALID_ARGUMENT,
                    "布局数据过大（上限 " + (MAX_LAYOUT_BYTES / 1024) + " KB），请减少自定义内容");
        }
        mapper.upsert(userId, json);
        return node;
    }

    /** 注销级联。放在这一层是因为删除语句属于账户域。 */
    @Transactional
    public int deleteByUser(long userId) {
        return mapper.deleteByUser(userId);
    }

    private JsonNode parse(String json) {
        try {
            return JSON.readTree(json);
        } catch (Exception exception) {
            // 存坏了的行不该让首页整页 500：退回默认布局，前端照常渲染。
            return defaultLayout();
        }
    }

    private JsonNode defaultLayout() {
        ObjectNode node = JSON.createObjectNode();
        node.put("version", 1);
        return node;
    }
}
