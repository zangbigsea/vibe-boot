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
          placeholder="请输入报表编码或标题"
          clearable
          style="width: 210px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="关联数据集">
        <el-select v-model="query.datasetCode" placeholder="请选择关联数据集" clearable style="width: 180px">
          <el-option v-for="ds in datasetOptions" :key="ds.code" :label="ds.name" :value="ds.code" />
        </el-select>
      </el-form-item>
      <el-form-item label="报表类型">
        <el-select v-model="query.reportType" placeholder="请选择报表类型" clearable style="width: 150px">
          <el-option label="明细表" value="DETAIL" />
          <el-option label="分组汇总表" value="SUMMARY" />
          <el-option label="交叉透视表" value="PIVOT" />
        </el-select>
      </el-form-item>
      <el-form-item label="发布状态">
        <el-select v-model="query.status" placeholder="请选择发布状态" clearable style="width: 158px">
          <el-option label="草稿" value="DRAFT" />
          <el-option label="已发布" value="PUBLISHED" />
          <el-option label="已下线" value="OFFLINE" />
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
      <el-button v-perm="'bi:report:create'" size="small" type="primary" icon="Plus" @click="openCreate">
        新增报表
      </el-button>
      <el-button v-perm="'bi:report:create'" size="small" icon="Upload" @click="openImportDialog">
        导入 JSON
      </el-button>
    </div>

    <el-table :data="rows" v-loading="loading" border stripe>
      <el-table-column prop="code" label="报表编码" width="230" align="left" fixed="left" show-overflow-tooltip />
      <el-table-column prop="title" label="报表标题" min-width="190" align="left" show-overflow-tooltip />
      <el-table-column prop="datasetCode" label="关联数据集" width="150" align="left" show-overflow-tooltip />
      <el-table-column label="报表类型" width="120" align="center">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ reportTypeLabel(row.reportType) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="版本" width="80" align="center">
        <template #default="{ row }">
          {{ row.currentVersion > 0 ? `v${row.currentVersion}` : '-' }}
        </template>
      </el-table-column>
      <el-table-column label="挂载菜单" width="95" align="center">
        <template #default="{ row }">
          {{ row.mountMenu ? '是' : '否' }}
        </template>
      </el-table-column>
      <el-table-column label="发布状态" width="105" align="center">
        <template #default="{ row }">
          <span class="status-dot-wrap">
            <span class="status-dot" :class="row.status === 'PUBLISHED' ? 'status-dot--active' : 'status-dot--inactive'" />
            <span>{{ statusLabel(row.status) }}</span>
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="updatedAt" label="更新时间" :width="DATETIME_COL_WIDTH" align="center" />
      <el-table-column label="操作" :width="ACTION_COL_WIDTH_DOUBLE" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'bi:report:update'" size="small" type="primary" link icon="Edit" @click="openEdit(row.id)">
            设计
          </el-button>
          <el-dropdown trigger="click" @command="(cmd: string) => handleRowCommand(cmd, row)">
            <el-button size="small" type="primary" link>
              更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="publish">发布与授权</el-dropdown-item>
                <el-dropdown-item command="view" :disabled="row.status !== 'PUBLISHED'">查看报表</el-dropdown-item>
                <el-dropdown-item command="versions">版本历史与回滚</el-dropdown-item>
                <el-dropdown-item command="offline" :disabled="row.status !== 'PUBLISHED'">下线报表</el-dropdown-item>
                <el-dropdown-item command="clone" divided>复制报表</el-dropdown-item>
                <el-dropdown-item command="exportJson">导出 JSON</el-dropdown-item>
                <el-dropdown-item command="delete" divided>删除报表</el-dropdown-item>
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

    <!-- 报表低代码设计器抽屉 -->
    <el-drawer
      v-model="designerVisible"
      :title="editingId ? `设计报表 - ${form.title || form.code}` : '新增低代码报表'"
      size="88%"
      :close-on-press-escape="true"
      destroy-on-close
    >
      <el-tabs v-model="activeTab" @tab-change="handleTabChange">
        <!-- Tab 1: 基础信息与数据集 -->
        <el-tab-pane label="1. 基础与数据集" name="basic">
          <el-form
            ref="formRef"
            :model="form"
            :rules="rules"
            label-width="115px"
            label-position="left"
            require-asterisk-position="right"
          >
            <el-divider content-position="left">基础标识与模式</el-divider>
            <el-row :gutter="16">
              <el-col :span="12">
                <el-form-item label="报表编码" prop="code">
                  <el-input
                    v-model="form.code"
                    :readonly="Boolean(editingId)"
                    placeholder="请输入小写英文编码（如 sales_region_report）"
                  />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="报表标题" prop="title">
                  <el-input v-model="form.title" placeholder="请输入报表显示标题" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="关联数据集" prop="datasetCode">
                  <el-select
                    v-model="form.datasetCode"
                    filterable
                    placeholder="请选择数据集"
                    style="width: 100%"
                    @change="handleDatasetChange"
                  >
                    <el-option v-for="ds in datasetOptions" :key="ds.code" :label="`${ds.name} (${ds.code})`" :value="ds.code" />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="报表类型" prop="reportType">
                  <el-radio-group v-model="form.reportType">
                    <el-radio-button value="SUMMARY">分组汇总表</el-radio-button>
                    <el-radio-button value="DETAIL">明细表</el-radio-button>
                    <el-radio-button value="PIVOT">交叉透视表</el-radio-button>
                  </el-radio-group>
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="访问权限码" prop="permission">
                  <el-input v-model="form.permission" placeholder="请输入三段式权限码（如 bi:sales:view）" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="默认每页条数">
                  <el-select v-model="form.pageSize" placeholder="请选择默认页大小" style="width: 100%">
                    <el-option v-for="s in PAGE_SIZE_OPTIONS" :key="s" :label="`${s} 条/页`" :value="s" />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="底部合计行">
                  <el-switch v-model="form.summaryEnabled" active-text="开启" inactive-text="关闭" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="快速建模">
                  <el-button type="primary" plain icon="MagicStick" @click="autoFillFromDataset">
                    按数据集自动填充列与筛选器
                  </el-button>
                </el-form-item>
              </el-col>
              <el-col :span="24">
                <el-form-item label="业务说明">
                  <el-input v-model="form.description" type="textarea" :rows="2" placeholder="请输入报表业务口径说明" />
                </el-form-item>
              </el-col>
            </el-row>

            <el-divider content-position="left">菜单与默认排序</el-divider>
            <el-row :gutter="16">
              <el-col :span="8">
                <el-form-item label="挂载到菜单">
                  <el-switch v-model="form.mountMenu" active-text="挂载" inactive-text="不挂载" />
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="菜单图标">
                  <el-input v-model="form.menuIcon" placeholder="请输入图标名（如 Document）" />
                </el-form-item>
              </el-col>
              <el-col :span="8">
                <el-form-item label="菜单排序号">
                  <el-input-number v-model="form.menuOrder" :min="1" :max="999" style="width: 100%" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="默认排序字段">
                  <el-input v-model="form.defaultSort.field" placeholder="请输入默认排序字段编码（可选）" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="默认排序方向">
                  <el-radio-group v-model="form.defaultSort.direction">
                    <el-radio-button value="ASC">升序 (ASC)</el-radio-button>
                    <el-radio-button value="DESC">降序 (DESC)</el-radio-button>
                  </el-radio-group>
                </el-form-item>
              </el-col>
            </el-row>
          </el-form>
        </el-tab-pane>

        <!-- Tab 2: 列与透视配置 -->
        <el-tab-pane label="2. 列与透视配置" name="columns">
          <template v-if="form.reportType === 'PIVOT'">
            <el-form label-width="125px" label-position="left" style="max-width: 760px">
              <el-form-item label="行维度（可多选）">
                <el-select v-model="form.pivotConfig.rowDimensions" multiple placeholder="请选择行维度" style="width: 100%">
                  <el-option
                    v-for="d in selectedDataset?.dimensions || []"
                    :key="d.field"
                    :label="`${d.label} (${d.field})`"
                    :value="d.field"
                  />
                </el-select>
              </el-form-item>
              <el-form-item label="列维度（交叉列）">
                <el-select v-model="form.pivotConfig.columnDimension" placeholder="请选择列维度" style="width: 100%">
                  <el-option
                    v-for="d in selectedDataset?.dimensions || []"
                    :key="d.field"
                    :label="`${d.label} (${d.field})`"
                    :value="d.field"
                  />
                </el-select>
              </el-form-item>
              <el-form-item label="聚合指标（可多选）">
                <el-select v-model="form.pivotConfig.metrics" multiple placeholder="请选择交叉聚合指标" style="width: 100%">
                  <el-option
                    v-for="m in selectedDataset?.metrics || []"
                    :key="m.field"
                    :label="`${m.label} (${m.field})`"
                    :value="m.field"
                  />
                </el-select>
              </el-form-item>
              <el-row :gutter="16">
                <el-col :span="8">
                  <el-form-item label="显示行合计列">
                    <el-switch v-model="form.pivotConfig.showRowTotal" />
                  </el-form-item>
                </el-col>
                <el-col :span="8">
                  <el-form-item label="显示列合计行">
                    <el-switch v-model="form.pivotConfig.showColTotal" />
                  </el-form-item>
                </el-col>
                <el-col :span="8">
                  <el-form-item label="列分桶上限">
                    <el-input-number v-model="form.pivotConfig.maxColumnBuckets" :min="1" :max="60" style="width: 100%" />
                  </el-form-item>
                </el-col>
              </el-row>
            </el-form>
          </template>

          <template v-else>
            <div class="toolbar-bar">
              <el-button size="small" type="primary" icon="Plus" @click="addColumn">新增列</el-button>
            </div>
            <el-table :data="form.columns" border stripe>
              <el-table-column label="顺序" width="90" align="center">
                <template #default="{ $index }">
                  <el-button link type="primary" :disabled="$index === 0" @click="moveColumn($index, -1)">上移</el-button>
                  <el-button link type="primary" :disabled="$index === form.columns.length - 1" @click="moveColumn($index, 1)">下移</el-button>
                </template>
              </el-table-column>
              <el-table-column label="字段编码" min-width="150">
                <template #default="{ row }">
                  <el-select
                    v-if="form.reportType === 'SUMMARY'"
                    v-model="row.field"
                    filterable
                    placeholder="请选择维度或指标"
                    style="width: 100%"
                    @change="(val: string) => onColumnFieldSelect(row, val)"
                  >
                    <el-option-group label="维度">
                      <el-option
                        v-for="d in selectedDataset?.dimensions || []"
                        :key="d.field"
                        :label="`${d.label} (${d.field})`"
                        :value="d.field"
                      />
                    </el-option-group>
                    <el-option-group label="指标">
                      <el-option
                        v-for="m in selectedDataset?.metrics || []"
                        :key="m.field"
                        :label="`${m.label} (${m.field})`"
                        :value="m.field"
                      />
                    </el-option-group>
                  </el-select>
                  <el-input v-else v-model="row.field" placeholder="请输入字段或物理列名" />
                </template>
              </el-table-column>
              <el-table-column label="列标题" min-width="130">
                <template #default="{ row }">
                  <el-input v-model="row.label" placeholder="请输入列标题" />
                </template>
              </el-table-column>
              <el-table-column label="多级表头分组" min-width="130">
                <template #default="{ row }">
                  <el-input v-model="row.groupTitle" placeholder="可选分组父标题" />
                </template>
              </el-table-column>
              <el-table-column label="对齐" width="105">
                <template #default="{ row }">
                  <el-select v-model="row.align" placeholder="对齐" style="width: 100%">
                    <el-option label="左对齐" value="left" />
                    <el-option label="居中" value="center" />
                    <el-option label="右对齐" value="right" />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="格式" width="125">
                <template #default="{ row }">
                  <el-select v-model="row.format" placeholder="格式" style="width: 100%">
                    <el-option label="文本" value="text" />
                    <el-option label="常规数值" value="number" />
                    <el-option label="人民币 (¥)" value="currency_cny" />
                    <el-option label="整数" value="integer" />
                    <el-option label="百分比 (%)" value="percent" />
                    <el-option label="日期" value="date" />
                    <el-option label="日期时间" value="datetime" />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="数据字典" width="140">
                <template #default="{ row }">
                  <el-select v-model="row.dictType" placeholder="可选字典" clearable style="width: 100%">
                    <el-option v-for="dt in dictTypes" :key="dt.code" :label="dt.name" :value="dt.code" />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column v-if="form.reportType === 'SUMMARY'" label="同环比" width="120">
                <template #default="{ row }">
                  <el-select v-model="row.compareType" placeholder="无" style="width: 100%">
                    <el-option label="无" value="NONE" />
                    <el-option label="环比上月" value="MOM" />
                    <el-option label="同比去年" value="YOY" />
                    <el-option label="较上周期" value="PREV_PERIOD" />
                  </el-select>
                </template>
              </el-table-column>
              <el-table-column label="排序" width="68" align="center">
                <template #default="{ row }">
                  <el-checkbox v-model="row.sortable" />
                </template>
              </el-table-column>
              <el-table-column label="条件高亮" width="105" align="center">
                <template #default="{ row, $index }">
                  <el-button link type="primary" size="small" @click="openHighlightDialog($index)">
                    {{ row.highlightRules?.length ? `已配 ${row.highlightRules.length} 条` : '配置' }}
                  </el-button>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="75" align="center">
                <template #default="{ $index }">
                  <el-button link type="danger" icon="Delete" @click="form.columns.splice($index, 1)">删除</el-button>
                </template>
              </el-table-column>
            </el-table>
          </template>
        </el-tab-pane>

        <!-- Tab 3: 筛选条件 -->
        <el-tab-pane label="3. 筛选条件" name="filters">
          <div class="toolbar-bar">
            <el-button size="small" type="primary" icon="Plus" @click="addFilter">新增筛选条件</el-button>
            <el-button size="small" icon="MagicStick" @click="syncFiltersFromDataset">同步数据集筛选器</el-button>
          </div>
          <el-table :data="form.filters" border stripe>
            <el-table-column label="筛选字段" min-width="160">
              <template #default="{ row }">
                <el-input v-model="row.field" placeholder="请输入数据集筛选字段名" />
              </template>
            </el-table-column>
            <el-table-column label="显示标签" min-width="160">
              <template #default="{ row }">
                <el-input v-model="row.label" placeholder="请输入标签名称" />
              </template>
            </el-table-column>
            <el-table-column label="控件类型" width="160">
              <template #default="{ row }">
                <el-select v-model="row.type" placeholder="请选择控件类型" style="width: 100%">
                  <el-option label="文本模糊匹配" value="text" />
                  <el-option label="字典下拉单选" value="select" />
                  <el-option label="日期范围" value="date_range" />
                  <el-option label="数值范围" value="number_range" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="关联字典" width="180">
              <template #default="{ row }">
                <el-select
                  v-model="row.dictType"
                  :disabled="row.type !== 'select'"
                  placeholder="请选择字典"
                  clearable
                  style="width: 100%"
                >
                  <el-option v-for="dt in dictTypes" :key="dt.code" :label="dt.name" :value="dt.code" />
                </el-select>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="80" align="center">
              <template #default="{ $index }">
                <el-button link type="danger" icon="Delete" @click="form.filters.splice($index, 1)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- Tab 4: 实时预览 -->
        <el-tab-pane label="4. 实时预览" name="preview">
          <div style="margin-bottom: 12px; display: flex; justify-content: flex-end">
            <el-button type="primary" plain icon="RefreshRight" @click="refreshPreview">刷新试跑预览</el-button>
          </div>
          <ReportRenderer v-if="previewMounted" ref="previewRef" :preview-spec="form" :embedded="true" />
        </el-tab-pane>
      </el-tabs>

      <template #footer>
        <div style="display: flex; justify-content: flex-end; gap: 10px">
          <el-button @click="designerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="saveDraft">保存草稿</el-button>
        </div>
      </template>
    </el-drawer>

    <!-- 条件高亮配置弹窗 -->
    <el-dialog v-model="highlightVisible" title="配置单元格条件高亮规则" width="760px" :close-on-press-escape="true">
      <div class="toolbar-bar">
        <el-button
          size="small"
          type="primary"
          icon="Plus"
          @click="editingHighlights.push({ operator: 'GTE', threshold: '', textColor: '#dc2626', bgColor: '#fef2f2' })"
        >
          新增规则
        </el-button>
      </div>
      <el-table :data="editingHighlights" border size="small">
        <el-table-column label="条件" width="130">
          <template #default="{ row }">
            <el-select v-model="row.operator" placeholder="条件" style="width: 100%">
              <el-option label="大于 (>)" value="GT" />
              <el-option label="大于等于 (>=)" value="GTE" />
              <el-option label="小于 (<)" value="LT" />
              <el-option label="小于等于 (<=)" value="LTE" />
              <el-option label="等于 (=)" value="EQ" />
              <el-option label="不等于 (<>)" value="NE" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="阈值" min-width="140">
          <template #default="{ row }">
            <el-input v-model="row.threshold" placeholder="请输入比较阈值" />
          </template>
        </el-table-column>
        <el-table-column label="文字颜色" width="140">
          <template #default="{ row }">
            <el-input v-model="row.textColor" placeholder="#dc2626" />
          </template>
        </el-table-column>
        <el-table-column label="背景颜色" width="140">
          <template #default="{ row }">
            <el-input v-model="row.bgColor" placeholder="#fef2f2" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="75" align="center">
          <template #default="{ $index }">
            <el-button link type="danger" icon="Delete" @click="editingHighlights.splice($index, 1)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="highlightVisible = false">关闭</el-button>
        <el-button type="primary" @click="applyHighlights">确定</el-button>
      </template>
    </el-dialog>

    <!-- 发布与授权弹窗 -->
    <el-dialog v-model="publishVisible" title="发布报表并同步菜单授权" width="680px" :close-on-press-escape="true">
      <el-form :model="publishForm" label-width="115px" label-position="left" require-asterisk-position="right">
        <el-form-item label="版本说明">
          <el-input v-model="publishForm.remark" placeholder="请输入本次发布变更说明（如：新增成交率汇总列）" />
        </el-form-item>
        <el-form-item label="访问权限码">
          <el-input v-model="publishForm.permission" placeholder="请输入权限码" />
        </el-form-item>
        <el-form-item label="挂载到菜单">
          <el-switch v-model="publishForm.mountMenu" active-text="挂载到「数据分析」目录" inactive-text="仅通过链接访问" />
        </el-form-item>
        <el-row v-if="publishForm.mountMenu" :gutter="16">
          <el-col :span="12">
            <el-form-item label="菜单图标">
              <el-input v-model="publishForm.menuIcon" placeholder="Document" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="菜单排序号">
              <el-input-number v-model="publishForm.menuOrder" :min="1" :max="999" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item v-if="publishForm.mountMenu" label="授权角色">
          <el-checkbox-group v-model="publishForm.authorizedRoleIds">
            <el-checkbox
              v-for="r in assignableRoles"
              :key="r.id"
              :value="r.id"
              :disabled="r.code === 'SUPER_ADMIN'"
            >
              {{ r.name }} ({{ r.code }})
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="publishVisible = false">关闭</el-button>
        <el-button type="primary" :loading="publishing" @click="confirmPublish">立即发布生效</el-button>
      </template>
    </el-dialog>

    <!-- 版本历史与回滚抽屉 -->
    <el-drawer v-model="versionsVisible" :title="`发布版本历史 - ${versionTargetTitle}`" size="60%" :close-on-press-escape="true">
      <el-table :data="versions" v-loading="loadingVersions" border stripe>
        <el-table-column label="版本号" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small">v{{ row.versionNo }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="150" show-overflow-tooltip />
        <el-table-column prop="remark" label="发布说明" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.remark || '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="publishedByName" label="发布人" width="110" align="center" />
        <el-table-column prop="publishedAt" label="发布时间" :width="DATETIME_COL_WIDTH" align="center" />
        <el-table-column label="操作" width="180" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="viewSnapshotJson(row)">查看配置</el-button>
            <el-popconfirm :title="`确定回滚至版本 v${row.versionNo}？`" @confirm="handleRollback(row.versionNo)">
              <template #reference>
                <el-button v-perm="'bi:report:publish'" link type="warning" size="small">回滚此版</el-button>
              </template>
            </el-popconfirm>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>

    <!-- 复制报表弹窗 -->
    <el-dialog v-model="cloneVisible" title="复制报表" width="520px" :close-on-press-escape="true">
      <el-form :model="cloneForm" label-width="100px" label-position="left" require-asterisk-position="right">
        <el-form-item label="新报表编码" required>
          <el-input v-model="cloneForm.newCode" placeholder="请输入新小写英文编码" />
        </el-form-item>
        <el-form-item label="新报表标题">
          <el-input v-model="cloneForm.newTitle" placeholder="请输入新报表标题" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="cloneVisible = false">关闭</el-button>
        <el-button type="primary" :loading="cloning" @click="confirmClone">确定复制</el-button>
      </template>
    </el-dialog>

    <!-- 导入 JSON 弹窗 -->
    <el-dialog v-model="importVisible" title="导入报表 JSON 配置" width="720px" :close-on-press-escape="true">
      <el-form :model="importForm" label-width="100px" label-position="left">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="覆盖编码">
              <el-input v-model="importForm.code" placeholder="可选：覆盖 JSON 中的编码" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="覆盖标题">
              <el-input v-model="importForm.title" placeholder="可选：覆盖 JSON 中的标题" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="JSON 内容">
          <el-input
            v-model="importForm.configJson"
            type="textarea"
            :rows="12"
            placeholder="请粘贴通过「导出 JSON」得到的报表配置内容"
            style="font-family: Consolas, monospace"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="importVisible = false">关闭</el-button>
        <el-button type="primary" :loading="importing" @click="confirmImport">导入并创建草稿</el-button>
      </template>
    </el-dialog>

    <!-- 快照配置 JSON 查看弹窗 -->
    <el-dialog v-model="jsonPreviewVisible" title="历史版本配置快照" width="720px" :close-on-press-escape="true">
      <el-input v-model="jsonPreviewText" type="textarea" :rows="16" readonly style="font-family: Consolas, monospace" />
      <template #footer>
        <el-button @click="jsonPreviewVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
/**
 * 低代码 BI 报表管理与可视化设计器页面：
 * 支持明细表、分组汇总表（多级表头/同环比/条件高亮）与交叉透视表建模，
 * 具备草稿/已发布双态、一键发布挂菜单授权、版本快照追溯与回滚、复制及 JSON 导入导出能力。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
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
import { syncMenuRoutes } from '@/core/router'
import { useAuthStore } from '@/core/stores/auth'
import { uiNotify } from '@/core/utils/notify'
import ReportRenderer from './ReportRenderer.vue'
import {
  biApi,
  type DatasetOptionVO,
  type HighlightRule,
  type PublishVersionVO,
  type ReportColumnDef,
  type ReportSaveReq,
  type ReportSummaryVO,
  type RoleOptionVO
} from './api'

const router = useRouter()
const authStore = useAuthStore()

const loading = ref(false)
const saving = ref(false)
const publishing = ref(false)
const loadingVersions = ref(false)
const cloning = ref(false)
const importing = ref(false)

const rows = ref<ReportSummaryVO[]>([])
const total = ref(0)
const datasetOptions = ref<DatasetOptionVO[]>([])
const dictTypes = ref<SysDictType[]>([])
const assignableRoles = ref<RoleOptionVO[]>([])

const query = reactive({
  page: DEFAULT_PAGE,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  datasetCode: '',
  reportType: '',
  status: ''
})

const designerVisible = ref(false)
const editingId = ref<number | null>(null)
const activeTab = ref('basic')
const previewMounted = ref(false)
const previewRef = ref<InstanceType<typeof ReportRenderer>>()
const formRef = ref<FormInstance>()

const form = reactive<ReportSaveReq>({
  code: '',
  title: '',
  description: '',
  datasetCode: '',
  reportType: 'SUMMARY',
  permission: '',
  mountMenu: true,
  menuIcon: 'Document',
  menuOrder: 20,
  columns: [],
  pivotConfig: {
    rowDimensions: [],
    columnDimension: '',
    metrics: [],
    showRowTotal: true,
    showColTotal: true,
    maxColumnBuckets: 24
  },
  filters: [],
  defaultSort: { field: '', direction: 'ASC' },
  summaryEnabled: true,
  pageSize: DEFAULT_PAGE_SIZE
})

const rules: FormRules = {
  code: [
    { required: true, message: '请输入报表编码', trigger: 'blur' },
    { pattern: /^[a-z][a-z0-9_]{1,63}$/, message: '仅允许小写字母、数字和下划线，且以字母开头', trigger: 'blur' }
  ],
  title: [{ required: true, message: '请输入报表标题', trigger: 'blur' }],
  datasetCode: [{ required: true, message: '请选择关联数据集', trigger: 'change' }]
}

const selectedDataset = computed(() =>
  datasetOptions.value.find((d) => d.code === form.datasetCode)
)

const highlightVisible = ref(false)
const editingColIdx = ref(-1)
const editingHighlights = ref<HighlightRule[]>([])

const publishVisible = ref(false)
const publishTargetId = ref<number>(0)
const publishForm = reactive({
  remark: '',
  permission: '',
  mountMenu: true,
  menuIcon: 'Document',
  menuOrder: 20,
  authorizedRoleIds: [] as number[]
})

const versionsVisible = ref(false)
const versionTargetId = ref<number>(0)
const versionTargetTitle = ref('')
const versions = ref<PublishVersionVO[]>([])

const cloneVisible = ref(false)
const cloneTargetId = ref<number>(0)
const cloneForm = reactive({ newCode: '', newTitle: '' })

const importVisible = ref(false)
const importForm = reactive({ code: '', title: '', configJson: '' })

const jsonPreviewVisible = ref(false)
const jsonPreviewText = ref('')

function reportTypeLabel(type: string) {
  if (type === 'DETAIL') return '明细表'
  if (type === 'PIVOT') return '交叉透视表'
  return '分组汇总表'
}

function statusLabel(status: string) {
  if (status === 'PUBLISHED') return '已发布'
  if (status === 'OFFLINE') return '已下线'
  return '草稿'
}

async function loadData() {
  loading.value = true
  try {
    const res = await biApi.listReports({
      page: query.page,
      size: query.size,
      keyword: query.keyword.trim() || undefined,
      datasetCode: query.datasetCode || undefined,
      reportType: query.reportType || undefined,
      status: query.status || undefined
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function loadMeta() {
  const [datasets, dicts] = await Promise.all([biApi.listDatasetOptions(), systemApi.listDictTypes()])
  datasetOptions.value = datasets
  dictTypes.value = dicts
}

function handleSearch() {
  query.page = DEFAULT_PAGE
  loadData()
}

function handleReset() {
  query.keyword = ''
  query.datasetCode = ''
  query.reportType = ''
  query.status = ''
  handleSearch()
}

function resetForm() {
  editingId.value = null
  activeTab.value = 'basic'
  previewMounted.value = false
  Object.assign(form, {
    code: '',
    title: '',
    description: '',
    datasetCode: datasetOptions.value[0]?.code || '',
    reportType: 'SUMMARY',
    permission: '',
    mountMenu: true,
    menuIcon: 'Document',
    menuOrder: 20,
    columns: [],
    pivotConfig: {
      rowDimensions: [],
      columnDimension: '',
      metrics: [],
      showRowTotal: true,
      showColTotal: true,
      maxColumnBuckets: 24
    },
    filters: [],
    defaultSort: { field: '', direction: 'ASC' },
    summaryEnabled: true,
    pageSize: DEFAULT_PAGE_SIZE
  })
}

async function openCreate() {
  await loadMeta()
  resetForm()
  designerVisible.value = true
  formRef.value?.clearValidate()
}

async function openEdit(id: number) {
  await loadMeta()
  resetForm()
  const detail = await biApi.getReport(id)
  editingId.value = id
  Object.assign(form, {
    code: detail.code,
    title: detail.title,
    description: detail.description || '',
    datasetCode: detail.datasetCode,
    reportType: detail.reportType,
    permission: detail.permission,
    mountMenu: detail.mountMenu,
    menuIcon: detail.menuIcon || 'Document',
    menuOrder: detail.menuOrder ?? 20,
    columns: detail.columns ? JSON.parse(JSON.stringify(detail.columns)) : [],
    pivotConfig: detail.pivotConfig
      ? JSON.parse(JSON.stringify(detail.pivotConfig))
      : { rowDimensions: [], columnDimension: '', metrics: [], showRowTotal: true, showColTotal: true, maxColumnBuckets: 24 },
    filters: detail.filters ? JSON.parse(JSON.stringify(detail.filters)) : [],
    defaultSort: detail.defaultSort ? JSON.parse(JSON.stringify(detail.defaultSort)) : { field: '', direction: 'ASC' },
    summaryEnabled: detail.summaryEnabled,
    pageSize: detail.pageSize || DEFAULT_PAGE_SIZE
  })
  designerVisible.value = true
  formRef.value?.clearValidate()
}

function handleDatasetChange() {
  if (!form.permission && form.code) {
    form.permission = `bi:report:${form.code}`
  }
}

function autoFillFromDataset() {
  const ds = selectedDataset.value
  if (!ds) {
    uiNotify.warn('请先选择关联数据集')
    return
  }
  if (form.reportType === 'PIVOT') {
    form.pivotConfig.rowDimensions = ds.dimensions.slice(0, 1).map((d) => d.field)
    form.pivotConfig.columnDimension = ds.dimensions[1]?.field || ds.dimensions[0]?.field || ''
    form.pivotConfig.metrics = ds.metrics.slice(0, 2).map((m) => m.field)
  } else {
    const cols: ReportColumnDef[] = ds.dimensions.map((d) => ({
      field: d.field,
      label: d.label,
      align: 'center',
      format: 'text',
      dictType: d.dictType,
      sortable: true
    }))
    if (form.reportType === 'SUMMARY') {
      ds.metrics.forEach((m) => {
        cols.push({
          field: m.field,
          label: m.label,
          align: 'right',
          format: m.format || 'number',
          sortable: true,
          compareType: 'NONE',
          highlightRules: []
        })
      })
    }
    form.columns = cols
  }
  syncFiltersFromDataset()
  uiNotify.success('已按数据集智能填充报表列与筛选条件')
}

function syncFiltersFromDataset() {
  const ds = selectedDataset.value
  if (!ds) return
  form.filters = ds.filters.map((f) => ({
    field: f.field,
    label: f.label,
    type: f.type,
    dictType: f.dictType
  }))
}

function addColumn() {
  form.columns.push({
    field: '',
    label: '',
    align: 'left',
    format: 'text',
    sortable: false,
    compareType: 'NONE',
    highlightRules: []
  })
}

function moveColumn(idx: number, delta: number) {
  const target = idx + delta
  if (target < 0 || target >= form.columns.length) return
  const [item] = form.columns.splice(idx, 1)
  form.columns.splice(target, 0, item)
}

function onColumnFieldSelect(col: ReportColumnDef, field: string) {
  const ds = selectedDataset.value
  if (!ds) return
  const dim = ds.dimensions.find((d) => d.field === field)
  if (dim) {
    if (!col.label) col.label = dim.label
    col.align = 'center'
    col.format = 'text'
    col.dictType = dim.dictType
    return
  }
  const metric = ds.metrics.find((m) => m.field === field)
  if (metric) {
    if (!col.label) col.label = metric.label
    col.align = 'right'
    col.format = metric.format || 'number'
  }
}

function addFilter() {
  form.filters.push({ field: '', label: '', type: 'text' })
}

function openHighlightDialog(colIdx: number) {
  editingColIdx.value = colIdx
  const rulesList = form.columns[colIdx].highlightRules || []
  editingHighlights.value = JSON.parse(JSON.stringify(rulesList))
  highlightVisible.value = true
}

function applyHighlights() {
  if (editingColIdx.value >= 0) {
    form.columns[editingColIdx.value].highlightRules = editingHighlights.value.filter((r) => r.threshold !== '')
  }
  highlightVisible.value = false
}

function handleTabChange(name: string | number) {
  if (name === 'preview') {
    previewMounted.value = true
    previewRef.value?.refresh()
  }
}

function refreshPreview() {
  previewMounted.value = true
  previewRef.value?.refresh()
}

async function saveDraft() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    activeTab.value = 'basic'
    return
  }
  saving.value = true
  try {
    const payload: ReportSaveReq = {
      ...form,
      code: form.code.trim().toLowerCase(),
      title: form.title.trim(),
      permission: form.permission.trim() || `bi:report:${form.code.trim().toLowerCase()}`
    }
    if (editingId.value) {
      await biApi.updateReport(editingId.value, payload)
      uiNotify.success('报表草稿已保存')
    } else {
      await biApi.createReport(payload)
      uiNotify.success('报表草稿已创建')
    }
    designerVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

async function refreshUserMenus() {
  await authStore.fetchMe()
  syncMenuRoutes(authStore.menus)
}

async function handleRowCommand(cmd: string, row: ReportSummaryVO) {
  if (cmd === 'view') {
    router.push(`/bi/report/${row.code}`)
    return
  }
  if (cmd === 'publish') {
    const [detail, roles] = await Promise.all([biApi.getReport(row.id), biApi.listReportRoles()])
    assignableRoles.value = roles
    publishTargetId.value = row.id
    publishForm.remark = ''
    publishForm.permission = detail.permission
    publishForm.mountMenu = detail.mountMenu
    publishForm.menuIcon = detail.menuIcon || 'Document'
    publishForm.menuOrder = detail.menuOrder ?? 20
    const superAdmin = roles.find((r) => r.code === 'SUPER_ADMIN')
    const currentIds = new Set(detail.authorizedRoleIds || [])
    if (superAdmin) currentIds.add(superAdmin.id)
    publishForm.authorizedRoleIds = Array.from(currentIds)
    publishVisible.value = true
    return
  }
  if (cmd === 'versions') {
    versionTargetId.value = row.id
    versionTargetTitle.value = row.title
    versionsVisible.value = true
    loadingVersions.value = true
    try {
      versions.value = await biApi.listReportVersions(row.id)
    } finally {
      loadingVersions.value = false
    }
    return
  }
  if (cmd === 'offline') {
    await ElMessageBox.confirm(`确定下线报表「${row.title}」？下线后将从数据分析目录移除。`, '下线确认', {
      type: 'warning',
      confirmButtonText: '确定下线',
      cancelButtonText: '取消'
    })
    await biApi.offlineReport(row.id)
    uiNotify.success('报表已下线')
    await Promise.all([loadData(), refreshUserMenus()])
    return
  }
  if (cmd === 'clone') {
    cloneTargetId.value = row.id
    cloneForm.newCode = `${row.code}_copy`
    cloneForm.newTitle = `${row.title}（副本）`
    cloneVisible.value = true
    return
  }
  if (cmd === 'exportJson') {
    const jsonText = await biApi.exportReportJson(row.id)
    const blob = new Blob([jsonText], { type: 'application/json;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `${row.code}.report.json`
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)
    URL.revokeObjectURL(url)
    return
  }
  if (cmd === 'delete') {
    await ElMessageBox.confirm(`确定删除报表「${row.title} (${row.code})」？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确定删除',
      cancelButtonText: '取消'
    })
    await biApi.deleteReport(row.id)
    uiNotify.success('报表已删除')
    await Promise.all([loadData(), refreshUserMenus()])
  }
}

async function confirmPublish() {
  publishing.value = true
  try {
    await biApi.publishReport(publishTargetId.value, {
      remark: publishForm.remark,
      mountMenu: publishForm.mountMenu,
      menuIcon: publishForm.menuIcon,
      menuOrder: publishForm.menuOrder,
      permission: publishForm.permission,
      authorizedRoleIds: publishForm.authorizedRoleIds
    })
    uiNotify.success('报表发布成功，菜单与权限已实时生效')
    publishVisible.value = false
    await Promise.all([loadData(), refreshUserMenus()])
  } finally {
    publishing.value = false
  }
}

async function handleRollback(versionNo: number) {
  await biApi.rollbackReport(versionTargetId.value, versionNo)
  uiNotify.success(`已成功回滚至历史版本 v${versionNo}`)
  versions.value = await biApi.listReportVersions(versionTargetId.value)
  await Promise.all([loadData(), refreshUserMenus()])
}

function viewSnapshotJson(ver: PublishVersionVO) {
  try {
    jsonPreviewText.value = JSON.stringify(JSON.parse(ver.configJson), null, 2)
  } catch {
    jsonPreviewText.value = ver.configJson
  }
  jsonPreviewVisible.value = true
}

async function confirmClone() {
  cloning.value = true
  try {
    await biApi.cloneReport(cloneTargetId.value, cloneForm)
    uiNotify.success('报表复制成功')
    cloneVisible.value = false
    await loadData()
  } finally {
    cloning.value = false
  }
}

function openImportDialog() {
  importForm.code = ''
  importForm.title = ''
  importForm.configJson = ''
  importVisible.value = true
}

async function confirmImport() {
  importing.value = true
  try {
    await biApi.importReportJson(importForm)
    uiNotify.success('报表 JSON 导入成功')
    importVisible.value = false
    await loadData()
  } finally {
    importing.value = false
  }
}

onMounted(async () => {
  await loadMeta()
  await loadData()
})
</script>
