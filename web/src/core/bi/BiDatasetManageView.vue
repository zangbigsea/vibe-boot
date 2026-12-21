<template>
  <div class="page-card">
    <div class="section-title">
      <el-icon><Search /></el-icon>
      <span>查询条件</span>
    </div>
    <el-form :inline="true" :model="query" class="filter-bar">
      <el-form-item label="关键字">
        <el-input
          v-model="query.keyword"
          placeholder="请输入数据集编码或名称"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="来源类型">
        <el-select v-model="query.sourceType" placeholder="请选择来源类型" clearable style="width: 160px">
          <el-option label="数据表/视图" value="table" />
          <el-option label="安全 SQL" value="safe_sql" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" placeholder="请选择状态" clearable style="width: 140px">
          <el-option label="启用" value="ACTIVE" />
          <el-option label="停用" value="DISABLED" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleSearch">查询</el-button>
        <el-button icon="RefreshRight" @click="handleReset">重置</el-button>
      </el-form-item>
    </el-form>

    <div class="section-title">
      <el-icon><List /></el-icon>
      <span>数据列表</span>
    </div>
    <div class="toolbar-bar">
      <el-button v-perm="'bi:dataset:create'" size="small" type="primary" icon="Plus" @click="openCreate">
        新增数据集
      </el-button>
    </div>

    <el-table :data="rows" v-loading="loading" border stripe>
      <el-table-column prop="code" label="数据集编码" width="160" align="left" fixed="left" show-overflow-tooltip />
      <el-table-column prop="name" label="数据集名称" min-width="180" align="left" show-overflow-tooltip />
      <el-table-column label="来源类型" width="120" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="row.sourceType === 'table' ? 'primary' : 'warning'" effect="plain">
            {{ row.sourceType === 'table' ? '数据表/视图' : '安全 SQL' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="sourceSummary" label="数据来源" min-width="150" align="left" show-overflow-tooltip />
      <el-table-column prop="dimensionCount" label="维度数" width="85" align="right" />
      <el-table-column prop="metricCount" label="指标数" width="85" align="right" />
      <el-table-column label="行级数据权限" width="120" align="center">
        <template #default="{ row }">
          <span class="status-dot-wrap">
            <span class="status-dot" :class="row.dataScopeEnabled ? 'status-dot--active' : 'status-dot--inactive'" />
            <span>{{ row.dataScopeEnabled ? '已开启' : '全量可见' }}</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <span class="status-dot-wrap">
            <span class="status-dot" :class="row.status === 'ACTIVE' ? 'status-dot--active' : 'status-dot--inactive'" />
            <span>{{ row.status === 'ACTIVE' ? '启用' : '停用' }}</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="updatedAt" label="更新时间" :width="DATETIME_COL_WIDTH" align="center" />
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_DOUBLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'bi:dataset:update'" size="small" type="primary" link icon="Edit" @click="openEdit(row.id)">
            编辑
          </el-button>
          <el-dropdown trigger="click" @command="(cmd: string) => handleRowCommand(cmd, row)">
            <el-button size="small" type="primary" link>
              更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="preview">在线试跑</el-dropdown-item>
                <el-dropdown-item command="delete" divided>删除数据集</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :page-sizes="PAGE_SIZE_OPTIONS"
        :total="total"
        :layout="PAGINATION_LAYOUT"
        @size-change="handleSearch"
        @current-change="loadData"
      />
    </div>

    <!-- 数据集可视化建模抽屉 -->
    <el-drawer
      v-model="drawerVisible"
      :title="editingId ? `编辑数据集 - ${form.name || form.code}` : '新增低代码数据集'"
      size="86%"
      :close-on-press-escape="true"
      destroy-on-close
    >
      <el-tabs v-model="activeTab">
        <!-- Tab 1: 基础信息与数据源 -->
        <el-tab-pane label="1. 基础与数据来源" name="source">
          <el-form
            ref="formRef"
            :model="form"
            :rules="rules"
            label-width="115px"
            label-position="left"
            require-asterisk-position="right"
          >
            <el-divider content-position="left">基础标识与权限</el-divider>
            <el-row :gutter="16">
              <el-col :span="12">
                <el-form-item label="数据集编码" prop="code">
                  <el-input
                    v-model="form.code"
                    :readonly="Boolean(editingId)"
                    placeholder="请输入小写英文编码（如 order_analysis）"
                  />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="数据集名称" prop="name">
                  <el-input v-model="form.name" placeholder="请输入数据集名称" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="查询权限码" prop="permission">
                  <el-input v-model="form.permission" placeholder="请输入权限码（如 bi:sales:view）" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="状态" prop="status">
                  <el-select v-model="form.status" placeholder="请选择状态" style="width: 100%">
                    <el-option label="启用" value="ACTIVE" />
                    <el-option label="停用" value="DISABLED" />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :span="24">
                <el-form-item label="业务说明">
                  <el-input v-model="form.description" type="textarea" :rows="2" placeholder="请输入数据集业务口径说明" />
                </el-form-item>
              </el-col>
            </el-row>

            <el-divider content-position="left">主库数据来源</el-divider>
            <el-row :gutter="16">
              <el-col :span="12">
                <el-form-item label="来源模式" prop="sourceType">
                  <el-radio-group v-model="form.sourceType">
                    <el-radio-button value="table">选择业务表/视图</el-radio-button>
                    <el-radio-button value="safe_sql">安全只读 SQL</el-radio-button>
                  </el-radio-group>
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="主日期字段">
                  <el-select
                    v-model="form.primaryDateField"
                    placeholder="请选择用于同环比计算的主日期字段"
                    clearable
                    style="width: 100%"
                  >
                    <el-option
                      v-for="col in detectedColumns"
                      :key="col.columnName"
                      :label="`${col.columnName}${col.remarks ? ` (${col.remarks})` : ''}`"
                      :value="col.columnName"
                    />
                    <el-option
                      v-for="dim in form.dimensions"
                      :key="`dim_${dim.field}`"
                      :label="`${dim.field} (${dim.label})`"
                      :value="dim.field"
                    />
                  </el-select>
                </el-form-item>
              </el-col>
            </el-row>

            <template v-if="form.sourceType === 'table'">
              <el-row :gutter="16">
                <el-col :span="12">
                  <el-form-item label="业务表/视图" prop="sourceTable">
                    <el-select
                      v-model="form.sourceTable"
                      filterable
                      placeholder="请选择主库业务表或视图"
                      style="width: 100%"
                      @change="handleTableChange"
                    >
                      <el-option
                        v-for="t in metaTables"
                        :key="t.tableName"
                        :label="`${t.tableName}${t.remarks ? ` - ${t.remarks}` : ''}`"
                        :value="t.tableName"
                      />
                    </el-select>
                  </el-form-item>
                </el-col>
                <el-col :span="12">
                  <el-button type="primary" plain icon="MagicStick" :loading="inspecting" @click="autoDetectFromTable(true)">
                    探测字段并智能生成维度与指标
                  </el-button>
                </el-col>
              </el-row>
            </template>

            <template v-else>
              <el-form-item label="只读 SQL" prop="sourceSql">
                <el-input
                  v-model="form.sourceSql"
                  type="textarea"
                  :rows="5"
                  placeholder="请输入单条只读 SELECT 语句（支持命名参数占位符，如 WHERE order_date >= :startDate）"
                  style="font-family: Consolas, monospace"
                />
              </el-form-item>
              <div style="margin-bottom: 16px; display: flex; gap: 12px; align-items: center">
                <el-button type="primary" plain icon="MagicStick" :loading="inspecting" @click="inspectSqlAndFill(true)">
                  校验 SQL 并自动填充维度与指标
                </el-button>
                <el-button size="small" icon="Plus" @click="addSqlParam">新增 SQL 动态参数</el-button>
              </div>

              <el-table v-if="form.sqlParams.length" :data="form.sqlParams" border size="small" style="margin-bottom: 16px">
                <el-table-column label="参数名（对应 :name）" min-width="150">
                  <template #default="{ row }">
                    <el-input v-model="row.name" placeholder="请输入参数名（如 startDate）" />
                  </template>
                </el-table-column>
                <el-table-column label="中文标签" min-width="150">
                  <template #default="{ row }">
                    <el-input v-model="row.label" placeholder="请输入中文标签" />
                  </template>
                </el-table-column>
                <el-table-column label="类型" width="140">
                  <template #default="{ row }">
                    <el-select v-model="row.type" placeholder="请选择类型" style="width: 100%">
                      <el-option label="字符串" value="STRING" />
                      <el-option label="数值" value="NUMBER" />
                      <el-option label="日期" value="DATE" />
                    </el-select>
                  </template>
                </el-table-column>
                <el-table-column label="默认值" min-width="150">
                  <template #default="{ row }">
                    <el-input v-model="row.defaultValue" placeholder="请输入默认值" />
                  </template>
                </el-table-column>
                <el-table-column label="操作" width="90" align="center">
                  <template #default="{ $index }">
                    <el-button link type="danger" icon="Delete" @click="form.sqlParams.splice($index, 1)">移除</el-button>
                  </template>
                </el-table-column>
              </el-table>
            </template>

            <el-divider content-position="left">行级数据权限</el-divider>
            <el-row :gutter="16">
              <el-col :span="8">
                <el-form-item label="启用数据隔离">
                  <el-switch v-model="form.dataScopeEnabled" active-text="开启" inactive-text="关闭" />
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="部门归属列">
                  <el-input v-model="form.deptColumn" :disabled="!form.dataScopeEnabled" placeholder="请输入部门列名（默认 dept_id）" />
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="负责人列">
                  <el-input v-model="form.userColumn" :disabled="!form.dataScopeEnabled" placeholder="请输入负责人列名（默认 owner_id）" />
                </el-form-item>
              </el-col>
            </el-row>
          </el-form>
        </el-tab-pane>

        <!-- Tab 2: 维度建模 -->
        <el-tab-pane label="2. 维度建模" name="dimensions">
          <div class="toolbar-bar">
            <el-button size="small" type="primary" icon="Plus" @click="addDimension">新增维度</el-button>
          </div>
          <el-table :data="form.dimensions" border stripe>
            <el-table-column label="字段编码" min-width="140">
              <template #default="{ row }">
                <el-input v-model="row.field" placeholder="请输入字段编码" />
              </template>
            </el-table-column>
            <el-table-column label="中文名称" min-width="140">
              <template #default="{ row }">
                <el-input v-model="row.label" placeholder="请输入中文名称" />
              </template>
            </el-table-column>
            <el-table-column label="物理列名" min-width="140">
              <template #default="{ row }">
                <el-input v-model="row.column" placeholder="请输入物理列名" />
              </template>
            </el-table-column>
            <el-table-column label="日期粒度" width="140">
              <template #default="{ row }">
                <el-select v-model="row.dateGranularity" placeholder="请选择粒度" style="width: 100%">
                  <el-option label="无截断" value="NONE" />
                  <el-option label="按日 (YYYY-MM-DD)" value="DAY" />
                  <el-option label="按周 (YYYY-Wxx)" value="WEEK" />
                  <el-option label="按月 (YYYY-MM)" value="MONTH" />
                  <el-option label="按年 (YYYY)" value="YEAR" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="关联数据字典" width="180">
              <template #default="{ row }">
                <el-select v-model="row.dictType" placeholder="请选择字典类型" clearable style="width: 100%">
                  <el-option v-for="dt in dictTypes" :key="dt.code" :label="`${dt.name} (${dt.code})`" :value="dt.code" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="90" align="center">
              <template #default="{ $index }">
                <el-button link type="danger" icon="Delete" @click="form.dimensions.splice($index, 1)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- Tab 3: 指标与衍生公式 -->
        <el-tab-pane label="3. 指标与衍生公式" name="metrics">
          <div class="toolbar-bar">
            <el-button size="small" type="primary" icon="Plus" @click="addMetric('BASE')">新增基础聚合指标</el-button>
            <el-button size="small" type="success" plain icon="Plus" @click="addMetric('DERIVED')">新增衍生计算指标</el-button>
          </div>

          <div v-if="baseMetricFields.length" class="formula-hint">
            <span>可用基础指标变量（点击可插入当前衍生公式）：</span>
            <el-tag
              v-for="m in baseMetricFields"
              :key="m.field"
              size="small"
              style="cursor: pointer"
              @click="appendVarToLastDerived(m.field)"
            >
              ${ {{ m.field }} } ({{ m.label || m.field }})
            </el-tag>
          </div>

          <el-table :data="form.metrics" border stripe>
            <el-table-column label="字段编码" min-width="135">
              <template #default="{ row }">
                <el-input v-model="row.field" placeholder="请输入字段编码" />
              </template>
            </el-table-column>
            <el-table-column label="中文名称" min-width="135">
              <template #default="{ row }">
                <el-input v-model="row.label" placeholder="请输入中文名称" />
              </template>
            </el-table-column>
            <el-table-column label="指标类型" width="120">
              <template #default="{ row }">
                <el-select v-model="row.kind" placeholder="请选择类型" style="width: 100%">
                  <el-option label="基础聚合" value="BASE" />
                  <el-option label="衍生公式" value="DERIVED" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="聚合函数 / 计算公式" min-width="290">
              <template #default="{ row }">
                <div v-if="row.kind === 'BASE'" style="display: flex; gap: 6px; align-items: center">
                  <el-select v-model="row.agg" placeholder="聚合" style="width: 135px">
                    <el-option label="SUM 求和" value="SUM" />
                    <el-option label="COUNT 计数" value="COUNT" />
                    <el-option label="COUNT_DISTINCT 去重" value="COUNT_DISTINCT" />
                    <el-option label="AVG 均值" value="AVG" />
                    <el-option label="MIN 最小" value="MIN" />
                    <el-option label="MAX 最大" value="MAX" />
                  </el-select>
                  <el-input v-model="row.column" placeholder="请输入物理列名" />
                </div>
                <el-input
                  v-else
                  v-model="row.expression"
                  placeholder="请输入公式（如 ${completed_amount} / ${total_amount}）"
                  style="font-family: Consolas, monospace"
                />
              </template>
            </el-table-column>
            <el-table-column label="条件聚合过滤" width="130" align="center">
              <template #default="{ row, $index }">
                <el-button
                  v-if="row.kind === 'BASE'"
                  size="small"
                  link
                  type="primary"
                  @click="openConditionDialog($index)"
                >
                  {{ row.conditions?.length ? `已配 ${row.conditions.length} 项` : '配置条件' }}
                </el-button>
                <span v-else>-</span>
              </template>
            </el-table-column>
            <el-table-column label="展示格式" width="135">
              <template #default="{ row }">
                <el-select v-model="row.format" placeholder="请选择格式" style="width: 100%">
                  <el-option label="常规数值" value="number" />
                  <el-option label="人民币 (¥)" value="currency_cny" />
                  <el-option label="整数" value="integer" />
                  <el-option label="百分比 (%)" value="percent" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="85" align="center">
              <template #default="{ $index }">
                <el-button link type="danger" icon="Delete" @click="form.metrics.splice($index, 1)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- Tab 4: 筛选器 -->
        <el-tab-pane label="4. 筛选器配置" name="filters">
          <div class="toolbar-bar">
            <el-button size="small" type="primary" icon="Plus" @click="addFilter">新增筛选器</el-button>
          </div>
          <el-table :data="form.filters" border stripe>
            <el-table-column label="筛选字段编码" min-width="140">
              <template #default="{ row }">
                <el-input v-model="row.field" placeholder="请输入字段编码" />
              </template>
            </el-table-column>
            <el-table-column label="物理列名" min-width="140">
              <template #default="{ row }">
                <el-input v-model="row.column" placeholder="请输入物理列名" />
              </template>
            </el-table-column>
            <el-table-column label="中文标签" min-width="140">
              <template #default="{ row }">
                <el-input v-model="row.label" placeholder="请输入中文标签" />
              </template>
            </el-table-column>
            <el-table-column label="控件类型" width="150">
              <template #default="{ row }">
                <el-select v-model="row.type" placeholder="请选择控件类型" style="width: 100%">
                  <el-option label="文本模糊匹配" value="text" />
                  <el-option label="字典下拉单选" value="select" />
                  <el-option label="日期范围" value="date_range" />
                  <el-option label="数值范围" value="number_range" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="关联字典" width="170">
              <template #default="{ row }">
                <el-select
                  v-model="row.dictType"
                  :disabled="row.type !== 'select'"
                  placeholder="请选择字典类型"
                  clearable
                  style="width: 100%"
                >
                  <el-option v-for="dt in dictTypes" :key="dt.code" :label="`${dt.name} (${dt.code})`" :value="dt.code" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="85" align="center">
              <template #default="{ $index }">
                <el-button link type="danger" icon="Delete" @click="form.filters.splice($index, 1)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- Tab 5: 在线试跑预览 -->
        <el-tab-pane label="5. 在线试跑预览" name="preview">
          <div class="filter-bar" style="justify-content: space-between; margin-bottom: 12px">
            <div style="display: flex; gap: 12px; align-items: center; flex-wrap: wrap">
              <el-radio-group v-model="previewMode">
                <el-radio-button value="AGGREGATED">聚合分析试跑（含衍生与同环比）</el-radio-button>
                <el-radio-button value="RAW">原始明细预览（前 20 条）</el-radio-button>
              </el-radio-group>
              <el-select
                v-if="previewMode === 'AGGREGATED'"
                v-model="previewCompareType"
                placeholder="请选择同环比模式"
                style="width: 165px"
              >
                <el-option label="无同环比" value="NONE" />
                <el-option label="环比上月 (MOM)" value="MOM" />
                <el-option label="同比去年 (YOY)" value="YOY" />
                <el-option label="较上周期" value="PREV_PERIOD" />
              </el-select>
            </div>
            <el-button type="primary" icon="VideoPlay" :loading="previewing" @click="runPreview">
              立即试跑（最多展示 20 条）
            </el-button>
          </div>

          <div v-if="previewMode === 'AGGREGATED' && previewResult?.kpis?.length" class="preview-kpi-grid">
            <div v-for="k in previewResult.kpis" :key="k.label" class="preview-kpi-card">
              <div class="preview-kpi-label">{{ k.label }}</div>
              <div class="preview-kpi-val">{{ formatPreviewValue(k.value, k.format) }}</div>
              <div v-if="k.growthRate !== null && k.growthRate !== undefined" class="preview-kpi-sub">
                较上期 {{ Number(k.growthRate) >= 0 ? '+' : '' }}{{ (Number(k.growthRate) * 100).toFixed(2) }}%
                （上期 {{ formatPreviewValue(k.previousValue, k.format) }}）
              </div>
            </div>
          </div>

          <el-table v-if="previewResult" v-loading="previewing" :data="previewResult.rows" border stripe max-height="420">
            <el-table-column
              v-for="col in previewResult.columns"
              :key="col.field"
              :prop="col.field"
              :label="col.label"
              :align="col.kind === 'metric' ? 'right' : 'left'"
              min-width="120"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ col.kind === 'metric' ? formatPreviewValue(row[col.field], col.format) : (row[col.field] ?? '-') }}
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-else description="点击“立即试跑”验证当前数据集配置与 SQL 查询结果" />
        </el-tab-pane>
      </el-tabs>

      <template #footer>
        <div style="display: flex; justify-content: flex-end; gap: 10px">
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="success" plain icon="VideoPlay" :loading="previewing" @click="jumpToPreview">
            试跑验证
          </el-button>
          <el-button type="primary" :loading="saving" @click="saveDataset">保存数据集</el-button>
        </div>
      </template>
    </el-drawer>

    <!-- 条件聚合规则编辑弹窗 -->
    <el-dialog
      v-model="condDialogVisible"
      title="配置基础指标条件过滤（CASE WHEN）"
      width="720px"
      :close-on-press-escape="true"
    >
      <div class="toolbar-bar">
        <el-button size="small" type="primary" icon="Plus" @click="editingConditions.push({ column: '', operator: 'EQ', value: '' })">
          新增过滤条件
        </el-button>
      </div>
      <el-table :data="editingConditions" border size="small">
        <el-table-column label="物理列名" min-width="160">
          <template #default="{ row }">
            <el-input v-model="row.column" placeholder="请输入列名（如 status）" />
          </template>
        </el-table-column>
        <el-table-column label="操作符" width="140">
          <template #default="{ row }">
            <el-select v-model="row.operator" placeholder="请选择" style="width: 100%">
              <el-option label="等于 (=)" value="EQ" />
              <el-option label="不等于 (<>)" value="NE" />
              <el-option label="大于 (>)" value="GT" />
              <el-option label="大于等于 (>=)" value="GTE" />
              <el-option label="小于 (<)" value="LT" />
              <el-option label="小于等于 (<=)" value="LTE" />
              <el-option label="包含 (IN)" value="IN" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="比较值（IN 用逗号分隔）" min-width="180">
          <template #default="{ row }">
            <el-input v-model="row.value" placeholder="请输入比较值（如 COMPLETED）" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" align="center">
          <template #default="{ $index }">
            <el-button link type="danger" icon="Delete" @click="editingConditions.splice($index, 1)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="condDialogVisible = false">关闭</el-button>
        <el-button type="primary" @click="applyConditions">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * 低代码 BI 数据集管理与可视化建模页面：
 * 支持主库业务表扫描、safe_sql 字段探测、维度/基础指标/条件聚合/衍生公式配置及在线试跑预览。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { systemApi, type SysDictType } from '@/core/api/system'
import {
  ACTION_COL_WIDTH_DOUBLE,
  DATETIME_COL_WIDTH,
  DEFAULT_PAGE,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZE_OPTIONS,
  PAGINATION_LAYOUT
} from '@/core/constants/ui'
import { uiNotify } from '@/core/utils/notify'
import {
  biApi,
  type BiDatasetSaveReq,
  type BiDatasetSummary,
  type ColumnMetaVO,
  type DatasetPreviewResult,
  type MetricCondition,
  type TableMetaVO
} from './api'

const loading = ref(false)
const saving = ref(false)
const inspecting = ref(false)
const previewing = ref(false)
const rows = ref<BiDatasetSummary[]>([])
const total = ref(0)

const metaTables = ref<TableMetaVO[]>([])
const detectedColumns = ref<ColumnMetaVO[]>([])
const dictTypes = ref<SysDictType[]>([])

const query = reactive({
  page: DEFAULT_PAGE,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  sourceType: '',
  status: ''
})

const drawerVisible = ref(false)
const editingId = ref<number | null>(null)
const activeTab = ref('source')
const formRef = ref<FormInstance>()

const form = reactive<BiDatasetSaveReq>({
  code: '',
  name: '',
  description: '',
  sourceType: 'table',
  sourceTable: '',
  sourceSql: '',
  permission: 'bi:dataset:query',
  primaryDateField: '',
  dataScopeEnabled: true,
  deptColumn: 'dept_id',
  userColumn: 'owner_id',
  status: 'ACTIVE',
  sqlParams: [],
  dimensions: [],
  metrics: [],
  filters: []
})

const rules: FormRules = {
  code: [
    { required: true, message: '请输入数据集编码', trigger: 'blur' },
    { pattern: /^[a-z][a-z0-9_]{1,63}$/, message: '仅允许小写字母、数字和下划线，且以字母开头', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入数据集名称', trigger: 'blur' }],
  permission: [{ required: true, message: '请输入查询权限码', trigger: 'blur' }]
}

const previewMode = ref<'RAW' | 'AGGREGATED'>('AGGREGATED')
const previewCompareType = ref<'NONE' | 'YOY' | 'MOM' | 'PREV_PERIOD'>('NONE')
const previewResult = ref<DatasetPreviewResult | null>(null)

const condDialogVisible = ref(false)
const editingMetricIndex = ref<number>(-1)
const editingConditions = ref<MetricCondition[]>([])

const baseMetricFields = computed(() => form.metrics.filter((m) => m.kind === 'BASE' && m.field))

/** 加载数据集分页列表 */
async function loadData() {
  loading.value = true
  try {
    const res = await biApi.listDatasets({
      page: query.page,
      size: query.size,
      keyword: query.keyword.trim() || undefined,
      sourceType: query.sourceType || undefined,
      status: query.status || undefined
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

/** 加载主库表列表与字典类型列表 */
async function loadMetaOptions() {
  const [tables, dicts] = await Promise.all([biApi.listMetaTables(), systemApi.listDictTypes()])
  metaTables.value = tables
  dictTypes.value = dicts
}

function handleSearch() {
  query.page = DEFAULT_PAGE
  loadData()
}

function handleReset() {
  query.keyword = ''
  query.sourceType = ''
  query.status = ''
  handleSearch()
}

function resetForm() {
  editingId.value = null
  activeTab.value = 'source'
  detectedColumns.value = []
  previewResult.value = null
  Object.assign(form, {
    code: '',
    name: '',
    description: '',
    sourceType: 'table',
    sourceTable: '',
    sourceSql: '',
    permission: 'bi:dataset:query',
    primaryDateField: '',
    dataScopeEnabled: true,
    deptColumn: 'dept_id',
    userColumn: 'owner_id',
    status: 'ACTIVE',
    sqlParams: [],
    dimensions: [],
    metrics: [],
    filters: []
  })
}

async function openCreate() {
  resetForm()
  await loadMetaOptions()
  drawerVisible.value = true
  formRef.value?.clearValidate()
}

async function openEdit(id: number, openPreviewTab = false) {
  resetForm()
  await loadMetaOptions()
  const detail = await biApi.getDataset(id)
  editingId.value = id
  Object.assign(form, {
    code: detail.code,
    name: detail.name,
    description: detail.description || '',
    sourceType: detail.sourceType,
    sourceTable: detail.sourceTable || '',
    sourceSql: detail.sourceSql || '',
    permission: detail.permission,
    primaryDateField: detail.primaryDateField || '',
    dataScopeEnabled: detail.dataScopeEnabled,
    deptColumn: detail.deptColumn || 'dept_id',
    userColumn: detail.userColumn || 'owner_id',
    status: detail.status,
    sqlParams: detail.sqlParams ? JSON.parse(JSON.stringify(detail.sqlParams)) : [],
    dimensions: detail.dimensions ? JSON.parse(JSON.stringify(detail.dimensions)) : [],
    metrics: detail.metrics ? JSON.parse(JSON.stringify(detail.metrics)) : [],
    filters: detail.filters ? JSON.parse(JSON.stringify(detail.filters)) : []
  })
  if (form.sourceType === 'table' && form.sourceTable) {
    detectedColumns.value = await biApi.listMetaTableColumns(form.sourceTable)
  }
  drawerVisible.value = true
  formRef.value?.clearValidate()
  if (openPreviewTab) {
    activeTab.value = 'preview'
    await runPreview()
  }
}

async function handleTableChange() {
  if (form.sourceTable) {
    detectedColumns.value = await biApi.listMetaTableColumns(form.sourceTable)
  }
}

/** 根据探测到的列结构智能填充维度、指标与筛选器 */
function applyDetectedColumns(cols: ColumnMetaVO[]) {
  detectedColumns.value = cols
  const existingDims = new Set(form.dimensions.map((d) => d.field))
  const existingMetrics = new Set(form.metrics.map((m) => m.field))
  const existingFilters = new Set(form.filters.map((f) => f.field))

  for (const col of cols) {
    if (col.suggestedRole === 'SYSTEM') continue
    const label = col.remarks || col.columnName
    if (col.suggestedRole === 'DATE') {
      if (!form.primaryDateField) {
        form.primaryDateField = col.columnName
      }
      if (!existingDims.has(col.columnName)) {
        form.dimensions.push({
          field: col.columnName,
          column: col.columnName,
          label,
          dateGranularity: 'MONTH'
        })
      }
      if (!existingFilters.has(col.columnName)) {
        form.filters.push({
          field: col.columnName,
          column: col.columnName,
          label,
          type: 'date_range'
        })
      }
    } else if (col.suggestedRole === 'METRIC') {
      const mField = `sum_${col.columnName}`
      if (!existingMetrics.has(mField)) {
        form.metrics.push({
          field: mField,
          kind: 'BASE',
          agg: 'SUM',
          column: col.columnName,
          label: `${label}合计`,
          format: col.dataType.toUpperCase().includes('DECIMAL') ? 'currency_cny' : 'number',
          conditions: []
        })
      }
    } else if (col.suggestedRole === 'DIMENSION') {
      if (!existingDims.has(col.columnName)) {
        form.dimensions.push({
          field: col.columnName,
          column: col.columnName,
          label,
          dateGranularity: 'NONE'
        })
      }
    }
  }
  if (!existingMetrics.has('record_count') && cols.length > 0) {
    form.metrics.push({
      field: 'record_count',
      kind: 'BASE',
      agg: 'COUNT',
      column: cols[0].columnName,
      label: '记录数',
      format: 'integer',
      conditions: []
    })
  }
}

async function autoDetectFromTable(fillModel: boolean) {
  if (!form.sourceTable) {
    uiNotify.warn('请先选择业务表或视图')
    return
  }
  inspecting.value = true
  try {
    const cols = await biApi.listMetaTableColumns(form.sourceTable)
    if (fillModel) {
      applyDetectedColumns(cols)
      uiNotify.success(`已探测 ${cols.length} 个字段并智能填充维度与推荐指标`)
    }
  } finally {
    inspecting.value = false
  }
}

async function inspectSqlAndFill(fillModel: boolean) {
  if (!form.sourceSql?.trim()) {
    uiNotify.warn('请先输入只读 SELECT SQL')
    return
  }
  inspecting.value = true
  try {
    const cols = await biApi.inspectSqlColumns(form.sourceSql, form.sqlParams)
    if (fillModel) {
      applyDetectedColumns(cols)
      uiNotify.success(`SQL 校验通过，已解析 ${cols.length} 个输出列`)
    }
  } finally {
    inspecting.value = false
  }
}

function addSqlParam() {
  form.sqlParams.push({ name: '', label: '', type: 'STRING', defaultValue: '' })
}

function addDimension() {
  form.dimensions.push({ field: '', column: '', label: '', dateGranularity: 'NONE' })
}

function addMetric(kind: 'BASE' | 'DERIVED') {
  if (kind === 'BASE') {
    form.metrics.push({ field: '', kind: 'BASE', agg: 'SUM', column: '', label: '', format: 'number', conditions: [] })
  } else {
    form.metrics.push({ field: '', kind: 'DERIVED', expression: '', label: '', format: 'percent' })
  }
}

function addFilter() {
  form.filters.push({ field: '', column: '', label: '', type: 'text' })
}

function appendVarToLastDerived(fieldName: string) {
  const derivedList = form.metrics.filter((m) => m.kind === 'DERIVED')
  if (!derivedList.length) {
    uiNotify.warn('请先新增一个衍生计算指标')
    return
  }
  const target = derivedList[derivedList.length - 1]
  target.expression = `${target.expression || ''}\${${fieldName}}`
}

function openConditionDialog(index: number) {
  editingMetricIndex.value = index
  const list = form.metrics[index].conditions || []
  editingConditions.value = JSON.parse(JSON.stringify(list))
  condDialogVisible.value = true
}

function applyConditions() {
  if (editingMetricIndex.value >= 0) {
    form.metrics[editingMetricIndex.value].conditions = editingConditions.value.filter((c) => c.column.trim())
  }
  condDialogVisible.value = false
}

async function runPreview() {
  previewing.value = true
  try {
    previewResult.value = await biApi.previewDataset({
      dataset: form,
      mode: previewMode.value,
      compareType: previewCompareType.value,
      filters: {}
    })
  } finally {
    previewing.value = false
  }
}

async function jumpToPreview() {
  activeTab.value = 'preview'
  await runPreview()
}

async function saveDataset() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    activeTab.value = 'source'
    return
  }
  saving.value = true
  try {
    const payload: BiDatasetSaveReq = {
      ...form,
      code: form.code.trim().toLowerCase(),
      name: form.name.trim(),
      permission: form.permission.trim()
    }
    if (editingId.value) {
      await biApi.updateDataset(editingId.value, payload)
      uiNotify.success('数据集更新成功')
    } else {
      await biApi.createDataset(payload)
      uiNotify.success('数据集创建成功')
    }
    drawerVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

async function handleRowCommand(cmd: string, row: BiDatasetSummary) {
  if (cmd === 'preview') {
    await openEdit(row.id, true)
    return
  }
  if (cmd === 'delete') {
    await ElMessageBox.confirm(`确定删除数据集「${row.name} (${row.code})」？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确定删除',
      cancelButtonText: '取消'
    })
    await biApi.deleteDataset(row.id)
    uiNotify.success('数据集已删除')
    await loadData()
  }
}

function formatPreviewValue(val: unknown, format?: string): string {
  if (val === null || val === undefined || val === '') return '-'
  const num = Number(val)
  if (Number.isNaN(num)) return String(val)
  if (format === 'currency_cny') {
    return `¥${num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
  }
  if (format === 'integer') {
    return Math.round(num).toLocaleString('zh-CN')
  }
  if (format === 'percent') {
    return `${(num * 100).toFixed(2)}%`
  }
  return num.toLocaleString('zh-CN', { maximumFractionDigits: 2 })
}

onMounted(loadData)
</script>

<style scoped>
.formula-hint {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  padding: 8px 12px;
  background: #f8fafc;
  border-radius: 6px;
  font-size: 13px;
  color: #475569;
}

.preview-kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(210px, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.preview-kpi-card {
  padding: 12px 14px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: #f8fafc;
}

.preview-kpi-label {
  font-size: 13px;
  color: #64748b;
}

.preview-kpi-val {
  margin-top: 4px;
  font-size: 20px;
  font-weight: 700;
  color: #0f172a;
}

.preview-kpi-sub {
  margin-top: 4px;
  font-size: 12px;
  color: #475569;
}
</style>
