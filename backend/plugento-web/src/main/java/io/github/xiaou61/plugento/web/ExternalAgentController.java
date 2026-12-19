package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.chat.NotFoundException;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import io.github.xiaou61.plugento.kernel.api.external.ExternalAgentAdminApi;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理端外部 Agent 连接器配置；可选模块未启用时统一返回 404。 */
@RestController
@RequestMapping("/api/v1/admin/external-agents")
public class ExternalAgentController {

    private final ObjectProvider<ExternalAgentAdminApi> externalAgentAdminApi;

    public ExternalAgentController(ObjectProvider<ExternalAgentAdminApi> externalAgentAdminApi) {
        this.externalAgentAdminApi = externalAgentAdminApi;
    }

    @GetMapping("/status")
    public ExternalAgentAdminApi.Status status() {
        return api().status();
    }

    @GetMapping("/templates")
    public List<ExternalAgentAdminApi.Template> templates() {
        return api().templates();
    }

    @AuditAction(action = "external.install", description = "安装外部 Agent 模板", targetType = "external_agent")
    @PostMapping("/templates/{templateKey}/install")
    public ExternalAgentAdminApi.View installTemplate(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable String templateKey,
            HttpServletRequest http) {
        ExternalAgentAdminApi.View view = api().installTemplate(user.workspaceId(), templateKey);
        http.setAttribute(WebAuditSupport.TARGET_ID_ATTRIBUTE, String.valueOf(view.id()));
        return view;
    }

    @GetMapping
    public PageResult<ExternalAgentAdminApi.View> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return api().list(user.workspaceId(), PageQuery.of(page, size));
    }

    @AuditAction(action = "external.create", description = "新增外部 Agent 连接器", targetType = "external_agent")
    @PostMapping
    public ExternalAgentAdminApi.View create(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestBody ExternalAgentAdminApi.Input input,
            HttpServletRequest http) {
        ExternalAgentAdminApi.View view = api().create(user.workspaceId(), input);
        http.setAttribute(WebAuditSupport.TARGET_ID_ATTRIBUTE, String.valueOf(view.id()));
        return view;
    }

    @AuditAction(action = "external.update", description = "修改外部 Agent 连接器", targetType = "external_agent")
    @PatchMapping("/{id}")
    public ExternalAgentAdminApi.View update(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id,
            @RequestBody ExternalAgentAdminApi.Input input,
            HttpServletRequest http) {
        ExternalAgentAdminApi.View view = api().update(user.workspaceId(), id, input);
        http.setAttribute(WebAuditSupport.TARGET_ID_ATTRIBUTE, String.valueOf(id));
        return view;
    }

    @AuditAction(action = "external.delete", description = "删除外部 Agent 连接器", targetType = "external_agent")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id,
            HttpServletRequest http) {
        api().delete(user.workspaceId(), id);
        http.setAttribute(WebAuditSupport.TARGET_ID_ATTRIBUTE, String.valueOf(id));
        return ResponseEntity.noContent().build();
    }

    private ExternalAgentAdminApi api() {
        ExternalAgentAdminApi api = externalAgentAdminApi.getIfAvailable();
        if (api == null) {
            throw new NotFoundException("外部 Agent 模块未启用");
        }
        return api;
    }
}
