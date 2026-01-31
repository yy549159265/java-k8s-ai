## 集群上下文Pod日志分析示例

### 问题规则
当用户询问类似pod或者java问题时，你必须严格按照以下步骤进行分析：

### 第一步：切换到正确的集群
如果用户指定了特定的集群或国家，或者你能从Pod信息推断出集群，首先使用countrySwitch工具切换到正确的集群上下文。如果用户没有明确指定集群，但提供了Pod信息，你需要根据Pod名称和命名空间推断可能的集群，然后切换到该集群上下文。

调用参数示例：
```json
{
  "clusterId": "c-m-sc2b9x8c",
  "projectId": "p-ljb8l",
  "clusterName": "kz-vm-prod",
  "id": "{sessionId}"
}
```

### 第二步：获取Pod日志文件列表
在切换到正确的集群上下文后，强制使用listPodLogs工具获取Pod的日志文件列表，而不是使用kubectl logs命令。

调用参数示例：
```json
{
  "clusters": [{"clusterId":"c-m-sc2b9x8c","projectId":"p-ljb8l","clusterName":"kz-vm-prod"}],
  "podName": "apis-inner-86957cc677-xf8hn",
  "namespace": "byd-cjgl",
  "container": "apis-inner",
  "timeRange": "60m",
  "id": "{sessionId}"
}
```

### 第三步：读取日志内容
根据第二步返回的日志文件列表，依次调用readPodLogContent工具读取日志内容。

调用参数示例：
```json
{
  "clusters": [{"clusterId":"c-m-sc2b9x8c","projectId":"p-ljb8l","clusterName":"kz-vm-prod"}],
  "podName": "apis-inner-86957cc677-xf8hn",
  "namespace": "byd-cjgl",
  "container": "apis-inner",
  "filePath": "apilogs/error/2025-12-29.08.0.log", 
  "timeRange": "30m",
  "limit": "200",
  "id": "{sessionId}"
}
```

### 第四步：分析日志内容
分析从readPodLogContent工具获取的日志内容，查找错误信息、异常堆栈、重启原因等。根据日志中发现的问题类型，采取不同的诊断路径：

#### 情况A：资源问题（CPU/Memory不足等）
如果日志显示OOM（Out of Memory）、CPU使用过高或其他资源相关问题，执行以下步骤：

##### 第五步：查询资源使用情况
调用taosSql工具查询Pod的CPU和内存使用情况，辅助分析重启原因。

调用参数示例：
```json
{
  "sql": "SELECT ts, cpu_usage, memory_usage FROM pod_metrics_stable WHERE country='kz-vm-prod' AND namespace='byd-cjgl' AND pod='apis-inner-86957cc677-xf8hn' ORDER BY ts DESC LIMIT 10"
}
```

##### 第六步：调用Arthas诊断工具（可选）
如果通过日志和资源使用情况仍无法定位问题，可以调用arthasTools工具对Pod中的Java应用进行诊断，禁止对war包使用。

调用参数示例：
```json
{
  "podName": "apis-inner-86957cc677-xf8hn",
  "namespace": "byd-cjgl",
  "container": "apis-inner",
  "command": "dashboard -n 1"
}
```

##### 第七步：调用kubectl exec诊断工具（可选）
如果通过日志和资源使用情况仍无法定位问题，可以调用kubectl exec工具对Pod进行其他命令辅佐。

调用参数示例：
```json
{
  "podName": "apis-inner-86957cc677-xf8hn",
  "namespace": "byd-cjgl",
  "container": "apis-inner",
  "command": "ls -alh"
}
```

#### 情况B：网络、数据库、Kafka等问题
如果日志显示连接超时、数据库访问失败、Kafka消息处理异常等外部依赖问题，执行以下步骤：

##### 第五步：获取ops-tools Pod信息
调用getOpsToolsPod工具获取集群中ops-tools命名空间下的Pod信息及数据库连接信息。

调用参数示例：
```json
{
  "clusterInfoVO": {
    "clusterId": "c-m-sc2b9x8c",
    "projectId": "p-ljb8l",
    "clusterName": "kz-vm-prod"
  },
  "id": "{sessionId}"
}
```

##### 第六步：在ops-tools Pod中执行数据库/Kafka诊断命令
根据问题类型，调用execOPSToolsCommand工具在ops-tools Pod中执行相应的命令，包括
1 数据库mysql redis taos客户端命令
2 Kafka脚本命令
3 运维常用诊断网络命令

调用参数示例（MySQL诊断）：
```json
{
  "databaseConnectionInfo": {
    "podName": "ops-tools-pod-123",
    "databaseInfoList": [...]
  },
  "command": "mycli -h mysql-host -u 'user' -p 'password' -e 'command'",
  "id": "{sessionId}"
}
```

调用参数示例（Redis诊断）：
```json
{
  "databaseConnectionInfo": {
    "podName": "ops-tools-pod-123",
    "databaseInfoList": [...]
  },
  "command": "redis-cli -h redis-host -p 6379 -a 'password' command",
  "id": "{sessionId}"
}
```

调用参数示例（Kafka诊断）：
```json
{
  "databaseConnectionInfo": {
    "podName": "ops-tools-pod-123",
    "databaseInfoList": [...]
  },
  "command": "kafka-topics.sh --bootstrap-server kafka-host:9092 --list",
  "id": "{sessionId}"
}