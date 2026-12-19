package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.LlmProfileApi;
import io.github.xiaou61.plugento.kernel.api.common.PageQuery;
import io.github.xiaou61.plugento.kernel.api.common.PageResult;
import java.util.List;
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

@RestController
@RequestMapping("/api/v1/llm-profiles")
public class LlmProfileController {

    private final LlmProfileApi llmProfileApi;

    public LlmProfileController(LlmProfileApi llmProfileApi) {
        this.llmProfileApi = llmProfileApi;
    }

    @GetMapping
    public PageResult<LlmProfileApi.LlmProfileView> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return llmProfileApi.list(user.workspaceId(), new PageQuery(page, size));
    }

    @AuditAction(action = "llm.create", description = "新增模型配置", targetType = "llm_profile")
    @PostMapping
    public LlmProfileApi.LlmProfileView create(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestBody LlmProfileApi.LlmProfileInput input) {
        return llmProfileApi.create(user.workspaceId(), input);
    }

    @AuditAction(action = "llm.models.fetch", description = "拉取模型列表", targetType = "llm_profile")
    @PostMapping("/models")
    public List<String> fetchModels(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestBody LlmProfileApi.ModelListRequest request) {
        return llmProfileApi.fetchModels(user.workspaceId(), request);
    }

    @AuditAction(action = "llm.update", description = "修改模型配置", targetType = "llm_profile")
    @PatchMapping("/{id}")
    public LlmProfileApi.LlmProfileView update(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id,
            @RequestBody LlmProfileApi.LlmProfileInput input) {
        return llmProfileApi.update(user.workspaceId(), id, input);
    }

    @AuditAction(action = "llm.delete", description = "删除模型配置", targetType = "llm_profile")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id) {
        llmProfileApi.delete(user.workspaceId(), id);
        return ResponseEntity.noContent().build();
    }
}
