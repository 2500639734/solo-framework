#!/usr/bin/env python3
"""运行本地 Redis、MySQL 集成测试，凭证仅通过进程环境传递。"""

import json
import os
import subprocess
import shlex
import shutil
import sys
from pathlib import Path


def container(name):
    """读取本机容器配置，返回内容供内存内提取凭证。"""
    if shutil.which("docker") is None:
        return {}
    result = subprocess.run(["docker", "inspect", name], capture_output=True, text=True)
    return json.loads(result.stdout)[0] if result.returncode == 0 else {}


def test_environment():
    """读取本地测试凭证并构建子进程环境，不输出或落盘。"""
    env = os.environ.copy()
    mysql = container(env.get("SOLO_IT_MYSQL_CONTAINER", "mysql"))
    values = dict(
        item.split("=", 1)
        for item in mysql.get("Config", {}).get("Env", [])
        if "=" in item
    )
    env.setdefault("SOLO_IT_MYSQL_USER", "root")
    env.setdefault("SOLO_IT_MYSQL_PASSWORD", values.get("MYSQL_ROOT_PASSWORD", ""))
    redis = container(env.get("SOLO_IT_REDIS_CONTAINER", "redis"))
    args = redis.get("Config", {}).get("Cmd", []) or []
    if "--requirepass" in args:
        env.setdefault("SOLO_IT_REDIS_PASSWORD", args[args.index("--requirepass") + 1])
    elif "SOLO_IT_REDIS_PASSWORD" not in env:
        # 本地 Redis 也可能从挂载文件读取密码，仅在内存中解析。
        for path in args:
            if path.endswith(".conf"):
                result = subprocess.run(
                    ["docker", "exec", env.get("SOLO_IT_REDIS_CONTAINER", "redis"), "cat", path],
                    capture_output=True, text=True,
                )
                for line in result.stdout.splitlines():
                    tokens = shlex.split(line, comments=True)
                    if len(tokens) == 2 and tokens[0] == "requirepass":
                        env["SOLO_IT_REDIS_PASSWORD"] = tokens[1]
    return env


def main():
    """执行完整测试和覆盖率检查，保留 Maven 退出状态。"""
    env = test_environment()
    # 仅打印执行范围，凭证不会写入文件或命令行参数。
    print("执行框架完整测试及本地 Redis/MySQL 集成测试。", flush=True)
    command = [
        "mvn", "-o", "-llr", "clean", "verify", "-Dsolo.it.enabled=true"
    ] + sys.argv[1:]
    return subprocess.call(command, env=env, cwd=Path(__file__).resolve().parent.parent)


if __name__ == "__main__":
    sys.exit(main())
