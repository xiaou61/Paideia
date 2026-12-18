package io.github.xiaou61.plugento.web;

import io.github.xiaou61.plugento.account.api.AuthenticatedUser;
import io.github.xiaou61.plugento.kernel.api.admin.LlmProfileApi;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/llm-profiles")
public class LlmProfileController {

    private final LlmProfileApi llmProfileApi;

    public LlmProfileController(LlmProfileApi llmProfileApi) {
        this.llmProfileApi = llmProfileApi;
    }

    @GetMapping
    public List<LlmProfileApi.LlmProfileView> list(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user) {
        return llmProfileApi.list(user.workspaceId());
    }

    @PostMapping
    public LlmProfileApi.LlmProfileView create(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @RequestBody LlmProfileApi.LlmProfileInput input) {
        return llmProfileApi.create(user.workspaceId(), input);
    }

    @PatchMapping("/{id}")
    public LlmProfileApi.LlmProfileView update(
            @RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id,
            @RequestBody LlmProfileApi.LlmProfileInput input) {
        return llmProfileApi.update(user.workspaceId(), id, input);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@RequestAttribute(AuthFilter.PRINCIPAL_ATTRIBUTE) AuthenticatedUser user,
            @PathVariable long id) {
        llmProfileApi.delete(user.workspaceId(), id);
        return ResponseEntity.noContent().build();
    }
}
