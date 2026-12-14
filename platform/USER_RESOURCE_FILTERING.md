# 按用户过滤资源改动说明

## 范围

元建模后端通过 `user_resource_rel(user_id, resource_type, resource_id)` 记录资源关联。普通业务接口继续接收调用方传入的用户 ID。权限管理接口单独校验 iGIX 登录会话。

现有数据库 `sys_user_info.user_id` 和 `role_id` 为字符串，用户实体同步采用 String，并显式配置登录查询的字段映射，兼容 `admin` 等非数字用户 ID。没有改变既有登录接口或增加认证流程。

业务接口通过查询参数传递 `userId`；文件上传也可通过 multipart 表单字段传递。`userId` 支持数字字符串或外部用户标识，最大 128 个字符，区分大小写。空白值会报错。

未传 `userId` 时保留原有接口行为，不按用户过滤，也不自动为新建资源建立用户关联。这是兼容已有 Workbench、IDE 和设备平台调用的行为，不是安全隔离机制。

## 部署

1. 在元建模后端使用的数据库执行 `sql/v5_user_resource_rel.sql` 和 `sql/v7_user_device_scope.sql`。
2. 元建模后端配置 `permissions.runtime-url` 指向 iGIX 开发环境，`permissions.device-url` 指向设备接入平台。使用服务可访问的根地址，末尾不加斜杠。容器内的回环地址指向容器自身。
3. 设备接入平台配置 `PERMISSIONS_SCOPE_URL` 指向元建模后端的 `/internal/device-scope`。两端分别在 `permissions.service-key` 和 `PERMISSIONS_SERVICE_KEY` 配置相同的随机密钥。通过部署环境注入，避免将密钥放入前端或提交到版本库。若设备服务的两个变量都未配置，将兼容旧版，仅按模型过滤。
4. 部署元建模后端、设备接入平台和 Workbench。Workbench 的同源代理将 `/solo-mte-8080/` 转发到元建模后端根路径，保留原始 Host 和会话 Cookie。验证普通用户无法访问权限管理接口，并验证设备列表与管理页计数一致。

建表脚本可以重复执行，不会清空业务数据，也不会自动给历史数据分配用户。历史数据可以通过关联接口补充关系。

## 关联中的资源标识

| resource_type | resource_id 对应字段 |
| --- | --- |
| SCENE | `scene.scene_id`，即页面使用的场景逻辑 ID，不是 `scene.id` |
| DOMAIN | `domain.domain_id` |
| DEVICE_MODEL | `device_model.id`，不是字符串 `modelId` |
| TEMPLATE | `template.id`，不是外部模板库的 `template_id` |
| COMPONENT | `component.component_id` |
| DEVICE | `device.id`，即元建模后端的设备定义/Mapper 配置；不是设备接入平台的物理设备 ID |

三字段联合主键保证重复关联不产生重复记录。多个用户可以关联同一条业务数据。

## Workbench 权限管理

使用 iGIX 的 `admin` 登录后，进入“定制平台 → 权限管理 → 用户权限”。通过账号或姓名检索用户，选择后按真实用户 ID 编辑。每次最多返回 50 条查询结果，另含符合条件的管理员账号。领域、场景和设备模型独立选择，保存时不会删除其他类型的关联。

物理设备采用接入平台的字符串 `deviceId`。默认按模型自动可见，包含后续新接入的设备。切换为“仅显示指定设备”后，实际范围为已选模型对应的已接入设备与指定 ID 的交集。清空选择并保存可隐藏全部已接入设备。发现列表仍可显示未授权设备的基本信息。HTTP 请求使用最新范围，现有 WebSocket 连接每 30 秒刷新一次。

`user_device_scope` 中没有用户记录时按模型自动可见。有记录时，`device_ids` 为 JSON 数组，空数组代表不显示任何设备。切回自动模式会删除对应的范围记录。

## 关联接口

以下所有 `/user-resources` 接口均须携带 iGIX 会话 Cookie `caf_web_session`。服务端向 iGIX 核实当前会话的 `userInfo.userId` 为 `admin`。请求中的 `userId` 仅指定被管理的账号。

- `GET /user-resources/users?keyword=...` 按账号或姓名搜索。
- `GET /user-resources/permissions?userId=...` 返回当前选择和已接入设备目录。
- `PUT /user-resources/permissions?userId=...` 在请求体传入原始选择 `before` 和新选择 `selection`。两者均包含 `domains`、`scenes`、`models`、`inherit` 和 `devices`。并发修改返回 409，重新加载后再编辑。

查询某用户的全部直接关联：

```http
GET /user-resources?userId=user1
```

给用户关联已有资源（重复请求幂等；会检查类型和资源是否存在）：

```http
POST /user-resources
Content-Type: application/json

{"userId":"user1","resourceType":"SCENE","resourceId":100}
```

给 user2 关联相同 SCENE/100 即可共享该场景，不复制场景数据。

取消某用户的关联，只删关联记录：

```http
DELETE /user-resources?userId=user1&resourceType=SCENE&resourceId=100
```

关联不会自动级联授予整个领域或场景的模型、模板、组件。需要直接访问这些资源时，应分别建立关联；场景包导入会自动关联包内包含的这些资源。区域由所属场景的关联决定可见性。

## 查询和创建

列表、详情支持 `userId` 的业务接口：

- `/domains`、`/domains/{id}`、`/domains/templates`。
- `/scenes`、`/all-scenes`、`/scenes/{id}`。
- `/meta/device-models`、`/meta/device-models/page`、`/meta/device-models/{idOrModelId}`，以及 `/v1/device-types` 对应别名。
- `/templates`、`/templates/domain`、`/templates/{templateId}`。
- `/components`、`/components/{id}`。
- `/device/list`、`/device/page`、`/device/{id}`、`/device/mapper`。
- `/areas`、`/areas/buildAreaTree/{sceneId}`，继承场景关联。

例如 `GET /all-scenes?userId=user1` 只返回 user1 关联的场景。没有任何关联时返回空列表；不属于该用户的详情返回 404。

设备模型和设备的分页先按用户过滤再分页，分页总数对应过滤后的范围。设备模型带 `domainId` 的分页保留原有数组响应格式。

向 `/domains`、`/scenes`、`/meta/device-models`、`/templates`、`/components`、`/device` 发送创建请求时，在 URL 追加 `?userId=user1`，创建成功后自动建立关联。业务创建和关联写入处于同一事务。原有 JSON 请求体不需要新增字段。

## 导入和导出

```http
GET /scenes/download/100?userId=user1
POST /scenes/import?userId=user2
GET /domains/download/7?userId=user1
POST /domains/from-template?userId=user2
POST /templates/import?userId=user2
```

- 场景 ZIP 导出在 `manifest.json` 和 `scene.json` 写入 `userId`；领域 JSON 导出也包含 `userId`。
- 按用户导出时，只保留该用户直接关联的模型、模板和组件。
- 场景导入用户来源的优先级为：请求参数 `userId`、`scene.json.userId`、`manifest.json.userId`。
- 显式传 `userId=user2` 可以把 user1 导出的包关联给 user2；不校验两者身份一致。
- 场景导入为场景、领域和包中实际包含的模型、组件、模板增加关联，不将目标库同领域下其他资源自动关联给该用户。
- 资源继续按现有场景逻辑 ID、领域编码、模型 modelId、组件编码、外部模板 ID 匹配复用；关联插入幂等。模板重复导入直接复用本地记录。
- 保留现有资源导入更新行为，没有新增资源版本或内容冲突检查。同一资源的修改、重新导入仍可能影响所有关联用户。

## 删除与兼容边界

原有业务 DELETE 接口继续删除共享业务数据，并清理该资源所有用户的关联。仅希望从某用户视图移除资源时使用 `DELETE /user-resources`。

原有更新、发布、领域资源绑定等操作保持原语义，不按用户实施修改权限。旧的直接文件读写接口、静态资源、应用执行接口不属于本次数据库资源过滤范围。

本次没有修改 Workbench/IDE 前端、安装脚本、设备接入平台或物理设备 WebSocket。调用方仍需主动传 `userId`。没有新增默认场景或用户目录机制。

## 检查

新增测试覆盖双用户独立列表及共享资源、无关联的空结果、未传用户的兼容行为、模型分页与别名、模板内外部 ID、场景区域继承、配置包用户回填及覆盖、导出用户信息，以及 Mapper 参数绑定和 XML 加载。

测试使用模拟 Mapper 和独立 MVC 环境，不执行数据库迁移或修改部署环境。
