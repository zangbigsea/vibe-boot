<template>
  <div class="guide-page">
    <!-- 顶部平台概览 -->
    <el-card shadow="never" class="guide-hero">
      <div class="guide-hero-inner">
        <div>
          <div class="guide-badge">VibeBoot Platform Guide</div>
          <h2 class="guide-title">平台定位与开发说明</h2>
          <p class="guide-desc">
            VibeBoot 是面向 AI 协作与中小团队的极简 Java 单体应用底座：将认证鉴权、行级数据权限、系统管理、低代码 BI 与自动化护栏沉淀在冻结的
            <code>core/</code> 内，业务扩展统一落在 <code>modules/</code> 与配置文件中，让日常业务页面保持纯净，同时开发与验收有章可循。
          </p>
          <div class="tech-tags">
            <el-tag effect="plain" size="small">Java 17</el-tag>
            <el-tag effect="plain" size="small">Spring Boot 3.4</el-tag>
            <el-tag effect="plain" size="small">Spring Data JPA</el-tag>
            <el-tag effect="plain" size="small">Flyway + H2</el-tag>
            <el-tag effect="plain" size="small">Sa-Token</el-tag>
            <el-tag effect="plain" size="small">Vue 3 + Element Plus</el-tag>
            <el-tag effect="plain" size="small">ECharts 5</el-tag>
            <el-tag effect="plain" size="small">Tianai Captcha</el-tag>
          </div>
        </div>
        <div class="guide-hero-actions">
          <el-button type="primary" icon="ArrowLeft" @click="router.push('/')">返回工作台</el-button>
        </div>
      </div>
    </el-card>

    <!-- 核心底座能力 -->
    <el-row :gutter="16" style="margin-top: 16px">
      <el-col :xs="24" :md="8" style="margin-bottom: 16px">
        <el-card shadow="never" class="cap-card">
          <div class="cap-head">
            <span class="cap-icon cap-icon--blue">
              <el-icon><Lock /></el-icon>
            </span>
            <h3>RBAC 与行级数据权限</h3>
          </div>
          <p class="cap-text">
            基于 Sa-Token 实现接口鉴权与权限码控制，结合 <code>DataScopeSpecs</code> 自动按角色策略隔离
            <code>ALL</code> / <code>DEPT_AND_CHILD</code> / <code>DEPT</code> / <code>SELF</code> 四档行级数据范围。
          </p>
        </el-card>
      </el-col>

      <el-col :xs="24" :md="8" style="margin-bottom: 16px">
        <el-card shadow="never" class="cap-card">
          <div class="cap-head">
            <span class="cap-icon cap-icon--teal">
              <el-icon><DataAnalysis /></el-icon>
            </span>
            <h3>低代码报表与 BI 分析</h3>
          </div>
          <p class="cap-text">
            通过纯数据库低代码设计中心（数据集管理、报表管理与三栏 12 栅格看板设计器）在线建模、发布与版本回滚，后端以 JSqlParser AST
            白名单防注入并自动注入行级数据权限，支持图表联动、下钻及流式 Excel / CSV 导出。
          </p>
        </el-card>
      </el-col>

      <el-col :xs="24" :md="8" style="margin-bottom: 16px">
        <el-card shadow="never" class="cap-card">
          <div class="cap-head">
            <span class="cap-icon cap-icon--indigo">
              <el-icon><Checked /></el-icon>
            </span>
            <h3>安全防护与双护栏自检</h3>
          </div>
          <p class="cap-text">
            内置可开关的 Tianai 行为图像验证码、全局日期格式化、实体与 VO 分离约束、ArchUnit 架构规则与 JSON Schema 试查询护栏，一条命令校验全链路质量。
          </p>
        </el-card>
      </el-col>
    </el-row>

    <!-- 扩展开发流程 & 常用配置速查 -->
    <el-row :gutter="16">
      <el-col :xs="24" :lg="13" style="margin-bottom: 16px">
        <el-card shadow="never" class="section-card">
          <template #header>
            <div class="card-title">
              <el-icon><Cpu /></el-icon>
              <span>Vibe Coding 扩展开发流程</span>
            </div>
          </template>
          <div class="flow-list">
            <div class="flow-item">
              <span class="flow-num">1</span>
              <div>
                <div class="flow-heading">冻结底座，仅在扩展目录新增模块</div>
                <div class="flow-body">
                  不修改 <code>io.vibeboot.core.*</code> 与 <code>web/src/core/*</code>，在
                  <code>modules/&lt;biz&gt;/</code> 下按 4 文件垂直切片新增 Entity / Repository / Controller / Service，并实现
                  <code>ModuleSpec</code> 自动注册菜单与权限码。
                </div>
              </div>
            </div>

            <div class="flow-item">
              <span class="flow-num">2</span>
              <div>
                <div class="flow-heading">遵循五大工程规范体系</div>
                <div class="flow-body">
                  扩展开发前参照 <code>AGENTS.md</code> 与 <code>docs/standards/</code>（Java / UI / API / DB / BI 规范）：Controller 不暴露 JPA 实体、所有映射标注中文
                  <code>name</code>、表单必填星号居右、时间统一 <code>yyyy-MM-dd HH:mm:ss</code>。
                </div>
              </div>
            </div>

            <div class="flow-item">
              <span class="flow-num">3</span>
              <div>
                <div class="flow-heading">在线构建报表与分析看板</div>
                <div class="flow-body">
                  在「BI 设计中心」完成数据集建模（<code>/bi-design/datasets</code>）、独立报表配置（<code>/bi-design/reports</code>）与三栏 12 栅格看板编排（<code>/bi-design/dashboards</code>），发布后自动挂载至「数据分析」菜单并支持版本历史回滚。
                </div>
              </div>
            </div>

            <div class="flow-item">
              <span class="flow-num">4</span>
              <div>
                <div class="flow-heading">提交前运行自动化全量护栏</div>
                <div class="flow-body">
                  每次改动完成后运行 <code>scripts/verify.ps1</code>，一次性通过后端单测、ArchUnit 架构规则、Schema 试查询以及前端 TypeScript 与 Vite 编译检查。
                </div>
              </div>
            </div>
          </div>
        </el-card>
      </el-col>

      <el-col :xs="24" :lg="11" style="margin-bottom: 16px">
        <el-card shadow="never" class="section-card" style="margin-bottom: 16px">
          <template #header>
            <div class="card-title">
              <el-icon><Setting /></el-icon>
              <span>核心参数与本地命令</span>
            </div>
          </template>
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="图像验证码开关">
              <code>vibeboot.auth.captcha.enabled</code>（环境变量 <code>VIBEBOOT_CAPTCHA_ENABLED</code>，默认 <code>true</code>）
            </el-descriptions-item>
            <el-descriptions-item label="本地一键启动">
              <code>.\scripts\dev.ps1</code>（后端 8080 + 前端 5173）
            </el-descriptions-item>
            <el-descriptions-item label="全量护栏自检">
              <code>.\scripts\verify.ps1</code>（JUnit + ArchUnit + Schema + Vite）
            </el-descriptions-item>
            <el-descriptions-item label="接口类型同步">
              <code>.\scripts\sync-api.ps1</code>（从 OpenAPI 生成 TS 类型）
            </el-descriptions-item>
          </el-descriptions>
        </el-card>

        <el-card shadow="never" class="section-card">
          <template #header>
            <div class="card-title">
              <el-icon><User /></el-icon>
              <span>演示账号与数据权限范围</span>
            </div>
          </template>
          <el-table :data="demoAccounts" border size="small">
            <el-table-column prop="account" label="账号 / 密码" min-width="135" />
            <el-table-column prop="role" label="角色" width="95" align="center" />
            <el-table-column label="数据范围" width="135" align="center">
              <template #default="{ row }">
                <el-tag :type="row.tagType" size="small" effect="plain">{{ row.scope }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="说明" min-width="120" />
          </el-table>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
/**
 * 平台说明页：
 * 集中承载 VibeBoot 的架构定位、核心能力、Vibe Coding 扩展开发步骤、参数开关与演示账号说明，
 * 避免说明性内容干扰日常业务页面。
 */
import { useRouter } from 'vue-router'

const router = useRouter()

const demoAccounts = [
  {
    account: 'admin / admin123',
    role: '超级管理员',
    scope: 'ALL',
    tagType: 'primary' as const,
    remark: '查看全部门与系统管理功能'
  },
  {
    account: 'manager / manager123',
    role: '部门经理',
    scope: 'DEPT_AND_CHILD',
    tagType: 'success' as const,
    remark: '查看销售部及华东子部门数据'
  },
  {
    account: 'demo / demo123',
    role: '业务员',
    scope: 'SELF',
    tagType: 'warning' as const,
    remark: '仅查看本人创建的数据'
  }
]
</script>

<style scoped>
.guide-page {
  display: flex;
  flex-direction: column;
}

.guide-hero {
  border-radius: 12px;
  border: 1px solid #e2e8f0;
  background: linear-gradient(135deg, #ffffff 0%, #f0f9ff 100%);
}

.guide-hero-inner {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
}

.guide-badge {
  display: inline-block;
  padding: 2px 10px;
  margin-bottom: 8px;
  font-size: 11.5px;
  font-weight: 600;
  color: #1e9fff;
  background: #e0f2fe;
  border-radius: 999px;
}

.guide-title {
  margin: 0 0 8px;
  font-size: 20px;
  font-weight: 700;
  color: #0f172a;
}

.guide-desc {
  margin: 0 0 14px;
  max-width: 820px;
  font-size: 13.5px;
  line-height: 1.7;
  color: #475569;
}

.tech-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.cap-card {
  height: 100%;
  border-radius: 10px;
  border: 1px solid #eef2f7;
}

.cap-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.cap-head h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: #0f172a;
}

.cap-icon {
  width: 34px;
  height: 34px;
  border-radius: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
}

.cap-icon--blue {
  background: #eff6ff;
  color: #1e9fff;
}

.cap-icon--teal {
  background: #f0fdfa;
  color: #16baaa;
}

.cap-icon--indigo {
  background: #eef2ff;
  color: #6366f1;
}

.cap-text {
  margin: 0;
  font-size: 13px;
  line-height: 1.65;
  color: #64748b;
}

.section-card {
  border-radius: 10px;
  border: 1px solid #eef2f7;
}

.card-title {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 14.5px;
  font-weight: 600;
  color: #0f172a;
}

.flow-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.flow-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.flow-num {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: #eff6ff;
  color: #1e9fff;
  font-size: 12px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin-top: 2px;
}

.flow-heading {
  font-size: 13.5px;
  font-weight: 600;
  color: #0f172a;
  margin-bottom: 3px;
}

.flow-body {
  font-size: 12.5px;
  line-height: 1.65;
  color: #64748b;
}

.guide-page code {
  background: #f1f5f9;
  padding: 1px 5px;
  border-radius: 4px;
  font-size: 12px;
  color: #0f172a;
}
</style>
