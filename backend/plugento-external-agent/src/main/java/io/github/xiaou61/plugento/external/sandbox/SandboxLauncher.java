package io.github.xiaou61.plugento.external.sandbox;

import io.github.xiaou61.plugento.external.config.ExternalAgentProperties;
import io.github.xiaou61.plugento.external.persistence.ExternalAgentRow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 外部 Agent 进程启动器：LOCAL 为受信任本机模式，DOCKER 为推荐的隔离沙箱模式。
 * 子进程环境变量只包含最小基础变量与连接器显式配置的 env/secretEnv，不继承后端凭据。
 */
public final class SandboxLauncher {

    public static final String CONTAINER_WORKDIR = "/workspace";

    private final ExternalAgentProperties properties;

    public SandboxLauncher(ExternalAgentProperties properties) {
        this.properties = properties;
    }

    public Path workspaceDir(long workspaceId, long sessionId) {
        Path base = Path.of(properties.workspaceDir()).toAbsolutePath().normalize();
        Path dir = base.resolve("ws-" + workspaceId).resolve("s-" + sessionId).normalize();
        if (!dir.startsWith(base)) {
            throw new IllegalStateException("非法的工作目录路径");
        }
        try {
            Files.createDirectories(dir);
            return dir;
        } catch (IOException e) {
            throw new IllegalStateException("无法创建外部 Agent 工作目录：" + e.getMessage(), e);
        }
    }

    public Launched launch(ExternalAgentRow row, List<String> command, Path workspaceDir, long runId,
            Map<String, String> env) {
        if (command == null || command.isEmpty()) {
            throw new IllegalArgumentException("外部 Agent 启动命令为空");
        }
        String mode = row.sandboxMode == null || row.sandboxMode.isBlank()
                ? properties.defaultSandboxMode() : row.sandboxMode.trim().toUpperCase();
        try {
            if ("DOCKER".equals(mode)) {
                return launchDocker(row, command, workspaceDir, runId, env);
            }
            return launchLocal(command, workspaceDir, env);
        } catch (IOException e) {
            throw new IllegalStateException("无法启动外部 Agent 进程：" + e.getMessage(), e);
        }
    }

    private Launched launchLocal(List<String> command, Path workspaceDir, Map<String, String> env) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workspaceDir.toFile());
        builder.redirectErrorStream(false);
        Map<String, String> processEnv = builder.environment();
        String path = System.getenv("PATH");
        String home = System.getenv("HOME");
        processEnv.clear();
        if (path != null) {
            processEnv.put("PATH", path);
        }
        if (home != null) {
            processEnv.put("HOME", home);
        }
        processEnv.put("LANG", System.getenv().getOrDefault("LANG", "C.UTF-8"));
        processEnv.putAll(env);
        return new Launched(builder.start(), workspaceDir.toAbsolutePath().toString(), false, null, null);
    }

    private Launched launchDocker(ExternalAgentRow row, List<String> command, Path workspaceDir, long runId,
            Map<String, String> env) throws IOException {
        String image = row.sandboxImage == null ? "" : row.sandboxImage.trim();
        if (image.isEmpty()) {
            throw new IllegalArgumentException("DOCKER 沙箱模式需要为连接器配置沙箱镜像（sandboxImage）");
        }
        String containerName = "plugento-ext-" + runId;
        String docker = properties.dockerCommand();
        List<String> args = new ArrayList<>();
        args.add(docker);
        args.add("run");
        args.add("--rm");
        args.add("-i");
        args.add("--name");
        args.add(containerName);
        args.add("--workdir");
        args.add(CONTAINER_WORKDIR);
        args.add("--volume");
        args.add(workspaceDir.toAbsolutePath() + ":" + CONTAINER_WORKDIR + ":rw");
        args.add("--network");
        args.add(properties.dockerNetwork());
        args.add("--cpus");
        args.add("1");
        args.add("--memory");
        args.add("512m");
        args.add("--pids-limit");
        args.add("128");
        args.add("--cap-drop");
        args.add("ALL");
        args.add("--security-opt");
        args.add("no-new-privileges");
        args.add("--tmpfs");
        args.add("/tmp:rw,size=128m");
        for (String key : env.keySet()) {
            args.add("-e");
            args.add(key);
        }
        args.add(image);
        args.addAll(command);

        ProcessBuilder builder = new ProcessBuilder(args);
        builder.redirectErrorStream(false);
        Map<String, String> processEnv = builder.environment();
        processEnv.clear();
        processEnv.putAll(env);
        String path = System.getenv("PATH");
        String home = System.getenv("HOME");
        if (path != null) {
            processEnv.put("PATH", path);
        }
        if (home != null) {
            processEnv.put("HOME", home);
        }
        return new Launched(builder.start(), CONTAINER_WORKDIR, true, containerName, docker);
    }

    /** 一次已启动的外部 Agent 进程（本地进程或 docker run 客户端）。 */
    public static final class Launched {
        private final Process process;
        private final String agentCwd;
        private final boolean docker;
        private final String containerName;
        private final String dockerCommand;

        Launched(Process process, String agentCwd, boolean docker, String containerName, String dockerCommand) {
            this.process = process;
            this.agentCwd = agentCwd;
            this.docker = docker;
            this.containerName = containerName;
            this.dockerCommand = dockerCommand;
        }

        public Process process() {
            return process;
        }

        public String agentCwd() {
            return agentCwd;
        }

        public boolean docker() {
            return docker;
        }

        public void destroy() {
            try {
                process.toHandle().descendants().forEach(handle -> {
                    try {
                        handle.destroyForcibly();
                    } catch (RuntimeException ignored) {
                        // 子进程可能已退出
                    }
                });
            } catch (RuntimeException ignored) {
                // 无法枚举子进程时退化为只销毁顶层进程
            }
            try {
                process.destroy();
            } catch (RuntimeException ignored) {
                // 进程可能已退出
            }
            if (docker && containerName != null && dockerCommand != null) {
                try {
                    Process rm = new ProcessBuilder(dockerCommand, "rm", "-f", containerName)
                            .redirectErrorStream(true).start();
                    rm.onExit().orTimeout(3, TimeUnit.SECONDS).exceptionally(error -> {
                        rm.destroyForcibly();
                        return null;
                    });
                } catch (IOException | RuntimeException ignored) {
                    // 容器可能已随 --rm 清理
                }
            }
        }
    }
}
