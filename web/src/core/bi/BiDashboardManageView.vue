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
          placeholder="请输入看板编码或标题"
          clearable
          style="width: 210px"
          @keyup.enter="handleSearch"
        />
      </el-form-item>
      <el-form-item label="主题模式">
        <el-select v-model="query.theme" placeholder="请选择主题模式" clearable style="width: 150px">
          <el-option label="浅色标准" value="LIGHT" />
          <el-option label="深色大屏" value="DARK" />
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
      <el-button v-perm="'bi:dashboard:create'" size="small" type="primary" icon="Plus" @click="openCreate">
        新增看板
      </el-button>
      <el-button v-perm="'bi:dashboard:create'" size="small" icon="Upload" @click="openImportDialog">
        导入 JSON
      </el-button>
    </div>

    <el-table :data="rows" v-loading="loading" border stripe>
      <el-table-column prop="code" label="看板编码" width="210" align="left" fixed="left" show-overflow-tooltip />
      <el-table-column prop="title" label="看板标题" min-width="200" align="left" show-overflow-tooltip />
      <el-table-column label="主题模式" width="110" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="row.theme === 'DARK' ? 'info' : 'primary'" effect="plain">
            {{ row.theme === 'DARK' ? '深色大屏' : '浅色标准' }}
          </el-tag>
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
          <el-button v-perm="'bi:dashboard:update'" size="small" type="primary" link icon="Edit" @click="openEdit(row.id)">
            设计
          </el-button>
          <el-dropdown trigger="click" @command="(cmd: string) => handleRowCommand(cmd, row)">
            <el-button size="small" type="primary" link>
              更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="publish">发布与授权</el-dropdown-item>
                <el-dropdown-item command="view" :disabled="row.status !== 'PUBLISHED'">查看看板</el-dropdown-item>
                <el-dropdown-item command="versions">版本历史与回滚</el-dropdown-item>
                <el-dropdown-item command="offline" :disabled="row.status !== 'PUBLISHED'">下线看板</el-dropdown-item>
                <el-dropdown-item command="clone" divided>复制看板</el-dropdown-item>
                <el-dropdown-item command="exportJson">导出 JSON</el-dropdown-item>
                <el-dropdown-item command="delete" divided>删除看板</el-dropdown-item>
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

    <!-- 三栏 12 栅格可视化看板设计器抽屉 -->
    <el-drawer
      v-model="designerVisible"
      :title="editingId ? `设计看板 - ${form.title || form.code}` : '新增低代码看板'"
      size="95%"
      :close-on-press-escape="true"
      destroy-on-close
      class="designer-drawer"
    >
      <div class="designer-topbar">
        <div class="designer-topbar-left">
          <span class="designer-badge">{{ form.code || '未命名看板' }}</span>
          <el-radio-group v-model="form.theme" size="small">
            <el-radio-button value="LIGHT">浅色标准</el-radio-button>
            <el-radio-button value="DARK">深色大屏</el-radio-button>
          </el-radio-group>
          <el-button size="small" icon="Filter" @click="filterDialogVisible = true">
            全局筛选 ({{ form.globalFilters.length }})
          </el-button>
        </div>
        <div class="designer-topbar-right">
          <el-button size="small" icon="Refresh" @click="refreshAllCanvasPreviews">刷新数据</el-button>
          <el-button size="small" icon="View" @click="openFullPreview">整页预览</el-button>
          <el-button size="small" type="primary" :loading="saving" @click="saveDraft">保存草稿</el-button>
        </div>
      </div>

      <div class="designer-body">
        <!-- 左栏：组件库 -->
        <aside class="designer-palette">
          <div v-for="group in paletteGroups" :key="group.title" class="palette-group">
            <div class="palette-group-title">{{ group.title }}</div>
            <div
              v-for="item in group.items"
              :key="item.type"
              class="palette-item"
              draggable="true"
              @dragstart="onPaletteDragStart($event, item.type)"
              @click="addWidget(item.type)"
            >
              <span class="palette-item-label">{{ item.label }}</span>
              <span class="palette-item-sub">{{ item.hint }}</span>
            </div>
          </div>
        </aside>

        <!-- 中栏：12 栅格画布 -->
        <main
          class="designer-canvas"
          :class="form.theme === 'DARK' ? 'canvas-dark' : 'canvas-light'"
          @dragover.prevent
          @drop="onCanvasDrop"
        >
          <el-empty v-if="!form.widgets.length" description="从左侧点击或拖拽组件到此 12 栅格画布" />
          <el-row v-else :gutter="12">
            <el-col
              v-for="(w, idx) in form.widgets"
              :key="w.id"
              :xs="24"
              :md="toElSpan(w.grid?.colSpan)"
              style="margin-bottom: 12px"
            >
              <div
                class="canvas-widget"
                :class="{ 'is-selected': selectedWidgetId === w.id }"
                draggable="true"
                @dragstart="onWidgetDragStart($event, idx)"
                @dragover.prevent
                @drop.stop="onWidgetDrop($event, idx)"
                @click.stop="selectWidget(w.id)"
              >
                <div class="canvas-widget-header">
                  <span class="canvas-widget-title">{{ w.title }}</span>
                  <div class="canvas-widget-actions" @click.stop>
                    <el-select
                      v-model="w.grid.colSpan"
                      size="small"
                      :popper-class="form.theme === 'DARK' ? 'vb-bi-dark-popper' : ''"
                      style="width: 68px"
                    >
                      <el-option v-for="span in [3, 4, 5, 6, 7, 8, 12]" :key="span" :label="`${span}列`" :value="span" />
                    </el-select>
                    <el-dropdown trigger="click" @command="(cmd: string) => handleCanvasWidgetCmd(cmd, idx)">
                      <el-button link size="small" icon="MoreFilled" />
                      <template #dropdown>
                        <el-dropdown-menu>
                          <el-dropdown-item command="up" :disabled="idx === 0">上移</el-dropdown-item>
                          <el-dropdown-item command="down" :disabled="idx === form.widgets.length - 1">下移</el-dropdown-item>
                          <el-dropdown-item command="dup">复制组件</el-dropdown-item>
                          <el-dropdown-item command="del" divided>删除组件</el-dropdown-item>
                        </el-dropdown-menu>
                      </template>
                    </el-dropdown>
                  </div>
                </div>

                <!-- 画布组件实时预览正文 -->
                <div class="canvas-widget-body">
                  <div v-if="w.type === 'text'" class="canvas-text" :style="{ textAlign: w.textAlign || 'left', color: w.accentColor || undefined }">
                    {{ w.textContent || '请输入文本标题或说明' }}
                  </div>
                  <div v-else-if="w.type === 'report'" class="canvas-placeholder">
                    嵌入式报表：{{ reportTitle(w.reportCode) }}
                  </div>
                  <div v-else-if="w.type === 'tabs'" class="canvas-tabs-preview">
                    <div class="canvas-tabs-header">
                      <el-tag
                        v-for="pane in w.tabs || []"
                        :key="pane.id"
                        size="small"
                        :type="designerTabMap[w.id] === pane.id ? 'primary' : 'info'"
                        style="cursor: pointer"
                        @click.stop="designerTabMap[w.id] = pane.id"
                      >
                        {{ pane.label }} ({{ pane.widgets?.length || 0 }})
                      </el-tag>
                    </div>
                    <el-row :gutter="8" style="margin-top: 8px">
                      <el-col
                        v-for="child in currentPaneWidgets(w)"
                        :key="child.id"
                        :span="toElSpan(child.grid?.colSpan)"
                        style="margin-bottom: 8px"
                      >
                        <div
                          class="canvas-nested-chip"
                          :class="{ 'is-selected': selectedWidgetId === child.id }"
                          @click.stop="selectWidget(child.id)"
                        >
                          <span>{{ child.title }}</span>
                          <el-tag size="small" effect="plain">{{ child.type }}</el-tag>
                        </div>
                      </el-col>
                    </el-row>
                  </div>
                  <div v-else-if="w.type === 'kpi'" class="canvas-kpi">
                    <div class="canvas-kpi-val">
                      {{ formatValue(previewDataMap[w.id]?.value, previewDataMap[w.id]?.format) }}
                    </div>
                    <div class="canvas-kpi-label">{{ previewDataMap[w.id]?.label || w.metric || '未绑定指标' }}</div>
                  </div>
                  <BiChartWidget
                    v-else-if="isChartType(w.type)"
                    :type="w.type"
                    :chart-data="w.type === 'bar' || w.type === 'line' ? (previewDataMap[w.id] as ChartResult) : undefined"
                    :pie-data="w.type === 'pie' || w.type === 'funnel' ? (previewDataMap[w.id] as PieResult) : undefined"
                    :kpi-data="w.type === 'gauge' ? (previewDataMap[w.id] as KpiResult) : undefined"
                    :target-value="w.targetValue"
                    :chart-style="w.chartStyle"
                    :theme="form.theme"
                    :height="`${Math.min(260, w.grid?.height || (w.type === 'gauge' ? 160 : 220))}px`"
                  />
                  <div v-else-if="w.type === 'table'" class="canvas-placeholder">
                    汇总表格 · {{ w.columns?.length || 0 }} 列 {{ w.exportable ? '· 支持导出' : '' }}
                  </div>
                </div>
              </div>
            </el-col>
          </el-row>
        </main>

        <!-- 右栏：属性配置面板 -->
        <aside class="designer-inspector">
          <el-tabs v-model="inspectorTab">
            <el-tab-pane label="组件属性" name="widget">
              <el-empty v-if="!selectedWidget" description="点击画布中的组件进行配置" :image-size="60" />
              <el-form v-else label-position="top" size="small">
                <el-form-item label="组件标题">
                  <el-input v-model="selectedWidget.title" placeholder="请输入组件标题" />
                </el-form-item>
                <el-row :gutter="8">
                  <el-col :span="12">
                    <el-form-item label="栅格宽度 (12列)">
                      <el-select v-model="selectedWidget.grid.colSpan" style="width: 100%">
                        <el-option label="1/4 (3)" :value="3" />
                        <el-option label="1/3 (4)" :value="4" />
                        <el-option label="1/2 (6)" :value="6" />
                        <el-option label="2/3 (8)" :value="8" />
                        <el-option label="全宽 (12)" :value="12" />
                      </el-select>
                    </el-form-item>
                  </el-col>
                  <el-col :span="12">
                    <el-form-item label="高度 (px)">
                      <el-select v-model="selectedWidget.grid.height" placeholder="默认" clearable style="width: 100%">
                        <el-option label="160" :value="160" />
                        <el-option label="240" :value="240" />
                        <el-option label="300" :value="300" />
                        <el-option label="380" :value="380" />
                        <el-option label="460" :value="460" />
                      </el-select>
                    </el-form-item>
                  </el-col>
                </el-row>

                <!-- 文本卡片配置 -->
                <template v-if="selectedWidget.type === 'text'">
                  <el-form-item label="文本内容">
                    <el-input v-model="selectedWidget.textContent" type="textarea" :rows="4" placeholder="请输入展示文本" />
                  </el-form-item>
                  <el-form-item label="对齐方式">
                    <el-radio-group v-model="selectedWidget.textAlign">
                      <el-radio-button value="left">左对齐</el-radio-button>
                      <el-radio-button value="center">居中</el-radio-button>
                      <el-radio-button value="right">右对齐</el-radio-button>
                    </el-radio-group>
                  </el-form-item>
                  <el-form-item label="文字颜色">
                    <el-input v-model="selectedWidget.accentColor" placeholder="可选，如 #38bdf8" />
                  </el-form-item>
                </template>

                <!-- 嵌入式报表配置 -->
                <template v-else-if="selectedWidget.type === 'report'">
                  <el-form-item label="引用已发布报表">
                    <el-select v-model="selectedWidget.reportCode" placeholder="请选择报表" filterable style="width: 100%">
                      <el-option v-for="r in publishedReports" :key="r.code" :label="`${r.title} (${r.code})`" :value="r.code" />
                    </el-select>
                  </el-form-item>
                </template>

                <!-- 多 Tab 容器配置 -->
                <template v-else-if="selectedWidget.type === 'tabs'">
                  <el-divider content-position="left">页签管理</el-divider>
                  <div v-for="(pane, pIdx) in selectedWidget.tabs || []" :key="pane.id" class="tab-editor-row">
                    <el-input v-model="pane.label" placeholder="页签名称" />
                    <el-button link type="danger" icon="Delete" @click="removeTabPane(selectedWidget, pIdx)" />
                  </div>
                  <el-button size="small" type="primary" plain icon="Plus" style="width: 100%; margin-bottom: 12px" @click="addTabPane(selectedWidget)">
                    新增页签
                  </el-button>
                  <el-form-item label="向当前选中页签添加子组件">
                    <el-select v-model="newChildType" placeholder="请选择子组件类型" style="width: 100%" @change="addChildToActivePane(selectedWidget)">
                      <el-option label="汇总表格" value="table" />
                      <el-option label="嵌入式报表" value="report" />
                      <el-option label="KPI 指标卡" value="kpi" />
                      <el-option label="柱状/条形图" value="bar" />
                      <el-option label="折线/面积图" value="line" />
                      <el-option label="饼图/环形图" value="pie" />
                      <el-option label="漏斗图" value="funnel" />
                      <el-option label="仪表盘" value="gauge" />
                      <el-option label="文本标题卡" value="text" />
                    </el-select>
                  </el-form-item>
                </template>

                <!-- 数据类组件配置 -->
                <template v-else>
                  <el-form-item label="绑定数据集">
                    <el-select
                      v-model="selectedWidget.dataset"
                      placeholder="请选择数据集"
                      filterable
                      style="width: 100%"
                      @change="onWidgetDatasetChange"
                    >
                      <el-option v-for="ds in datasetOptions" :key="ds.code" :label="`${ds.name} (${ds.code})`" :value="ds.code" />
                    </el-select>
                  </el-form-item>

                  <template v-if="selectedWidget.type === 'kpi' || selectedWidget.type === 'gauge'">
                    <el-form-item label="主指标">
                      <el-select v-model="selectedWidget.metric" placeholder="请选择主指标" style="width: 100%" @change="refreshSinglePreview(selectedWidget)">
                        <el-option v-for="m in selectedWidgetDataset?.metrics || []" :key="m.field" :label="m.label" :value="m.field" />
                      </el-select>
                    </el-form-item>
                    <el-form-item v-if="selectedWidget.type === 'kpi'" label="副指标（可选）">
                      <el-select v-model="selectedWidget.subMetric" placeholder="无" clearable style="width: 100%" @change="refreshSinglePreview(selectedWidget)">
                        <el-option v-for="m in selectedWidgetDataset?.metrics || []" :key="m.field" :label="m.label" :value="m.field" />
                      </el-select>
                    </el-form-item>
                    <el-form-item v-if="selectedWidget.type === 'kpi'" label="同环比对比">
                      <el-select v-model="selectedWidget.compareType" style="width: 100%" @change="refreshSinglePreview(selectedWidget)">
                        <el-option label="无" value="NONE" />
                        <el-option label="环比上月" value="MOM" />
                        <el-option label="同比去年" value="YOY" />
                        <el-option label="较上周期" value="PREV_PERIOD" />
                      </el-select>
                    </el-form-item>
                    <el-form-item v-if="selectedWidget.type === 'gauge'" label="仪表盘目标值">
                      <el-input-number v-model="selectedWidget.targetValue" :min="0.01" style="width: 100%" />
                    </el-form-item>
                  </template>

                  <template v-else-if="selectedWidget.type === 'pie' || selectedWidget.type === 'funnel'">
                    <el-form-item label="分类维度">
                      <el-select v-model="selectedWidget.dimension" placeholder="请选择维度" style="width: 100%" @change="refreshSinglePreview(selectedWidget)">
                        <el-option v-for="d in selectedWidgetDataset?.dimensions || []" :key="d.field" :label="d.label" :value="d.field" />
                      </el-select>
                    </el-form-item>
                    <el-form-item label="统计指标">
                      <el-select v-model="selectedWidget.metric" placeholder="请选择指标" style="width: 100%" @change="refreshSinglePreview(selectedWidget)">
                        <el-option v-for="m in selectedWidgetDataset?.metrics || []" :key="m.field" :label="m.label" :value="m.field" />
                      </el-select>
                    </el-form-item>
                    <el-form-item v-if="selectedWidget.type === 'pie'" label="环形图样式">
                      <el-switch v-model="ensureStyle(selectedWidget).donut" />
                    </el-form-item>
                  </template>

                  <template v-else-if="selectedWidget.type === 'bar' || selectedWidget.type === 'line'">
                    <el-form-item label="X 轴维度">
                      <el-select v-model="selectedWidget.xAxis" placeholder="请选择维度" style="width: 100%" @change="refreshSinglePreview(selectedWidget)">
                        <el-option v-for="d in selectedWidgetDataset?.dimensions || []" :key="d.field" :label="d.label" :value="d.field" />
                      </el-select>
                    </el-form-item>
                    <el-form-item label="序列指标（可多选）">
                      <el-select v-model="selectedWidget.series" multiple placeholder="请选择指标" style="width: 100%" @change="refreshSinglePreview(selectedWidget)">
                        <el-option v-for="m in selectedWidgetDataset?.metrics || []" :key="m.field" :label="m.label" :value="m.field" />
                      </el-select>
                    </el-form-item>
                    <template v-if="selectedWidget.type === 'bar'">
                      <el-form-item label="堆叠柱状">
                        <el-switch v-model="ensureStyle(selectedWidget).stacked" />
                      </el-form-item>
                      <el-form-item label="横向条形图">
                        <el-switch v-model="ensureStyle(selectedWidget).horizontal" />
                      </el-form-item>
                    </template>
                    <template v-else>
                      <el-form-item label="平滑曲线">
                        <el-switch v-model="ensureStyle(selectedWidget).smooth" />
                      </el-form-item>
                      <el-form-item label="面积填充">
                        <el-switch v-model="ensureStyle(selectedWidget).area" />
                      </el-form-item>
                    </template>
                  </template>

                  <template v-else-if="selectedWidget.type === 'table'">
                    <el-form-item label="展示列（维度与指标）">
                      <el-select v-model="selectedWidget.columns" multiple placeholder="请选择列" style="width: 100%">
                        <el-option-group label="维度">
                          <el-option v-for="d in selectedWidgetDataset?.dimensions || []" :key="d.field" :label="d.label" :value="d.field" />
                        </el-option-group>
                        <el-option-group label="指标">
                          <el-option v-for="m in selectedWidgetDataset?.metrics || []" :key="m.field" :label="m.label" :value="m.field" />
                        </el-option-group>
                      </el-select>
                    </el-form-item>
                    <el-form-item label="允许导出 Excel">
                      <el-switch v-model="selectedWidget.exportable" />
                    </el-form-item>
                  </template>

                  <!-- 联动与下钻 -->
                  <template v-if="isCrossFilterSupported(selectedWidget.type)">
                    <el-divider content-position="left">联动与下钻</el-divider>
                    <el-form-item label="跨组件点击联动">
                      <el-switch v-model="selectedWidget.crossFilterEnabled" />
                    </el-form-item>
                    <el-form-item label="启用下钻报表">
                      <el-switch v-model="ensureDrill(selectedWidget).enabled" />
                    </el-form-item>
                    <template v-if="ensureDrill(selectedWidget).enabled">
                      <el-form-item label="下钻目标报表">
                        <el-select v-model="ensureDrill(selectedWidget).reportCode" placeholder="请选择报表" style="width: 100%">
                          <el-option v-for="r in publishedReports" :key="r.code" :label="r.title" :value="r.code" />
                        </el-select>
                      </el-form-item>
                      <el-form-item label="映射目标字段">
                        <el-input v-model="ensureDrill(selectedWidget).targetField" placeholder="默认同当前维度字段" />
                      </el-form-item>
                    </template>
                  </template>

                  <el-button size="small" type="primary" plain icon="Refresh" style="width: 100%" @click="refreshSinglePreview(selectedWidget)">
                    刷新此组件数据
                  </el-button>
                </template>
              </el-form>
            </el-tab-pane>

            <el-tab-pane label="看板设置" name="board">
              <el-form ref="boardFormRef" :model="form" :rules="boardRules" label-position="top" size="small" require-asterisk-position="right">
                <el-form-item label="看板编码" prop="code">
                  <el-input v-model="form.code" :readonly="Boolean(editingId)" placeholder="小写英文编码（如 ops_screen）" />
                </el-form-item>
                <el-form-item label="看板标题" prop="title">
                  <el-input v-model="form.title" placeholder="请输入看板标题" />
                </el-form-item>
                <el-form-item label="访问权限码" prop="permission">
                  <el-input v-model="form.permission" placeholder="如 bi:sales:view" />
                </el-form-item>
                <el-form-item label="业务说明">
                  <el-input v-model="form.description" type="textarea" :rows="2" placeholder="请输入看板说明" />
                </el-form-item>
                <el-form-item label="自动刷新间隔">
                  <el-select v-model="form.refreshIntervalSeconds" style="width: 100%">
                    <el-option label="关闭自动刷新" :value="0" />
                    <el-option label="每 30 秒" :value="30" />
                    <el-option label="每 1 分钟" :value="60" />
                    <el-option label="每 5 分钟" :value="300" />
                  </el-select>
                </el-form-item>
                <el-form-item label="挂载到菜单">
                  <el-switch v-model="form.mountMenu" active-text="挂载" inactive-text="不挂载" />
                </el-form-item>
                <el-row :gutter="8">
                  <el-col :span="12">
                    <el-form-item label="菜单图标">
                      <el-input v-model="form.menuIcon" placeholder="DataAnalysis" />
                    </el-form-item>
                  </el-col>
                  <el-col :span="12">
                    <el-form-item label="菜单排序号">
                      <el-input-number v-model="form.menuOrder" :min="1" :max="999" style="width: 100%" />
                    </el-form-item>
                  </el-col>
                </el-row>
              </el-form>
            </el-tab-pane>
          </el-tabs>
        </aside>
      </div>
    </el-drawer>

    <!-- 全局筛选器弹窗 -->
    <el-dialog v-model="filterDialogVisible" title="配置顶部全局筛选器" width="760px" :close-on-press-escape="true">
      <div class="toolbar-bar">
        <el-button size="small" type="primary" icon="Plus" @click="form.globalFilters.push({ field: '', label: '', type: 'text' })">
          新增筛选条件
        </el-button>
      </div>
      <el-table :data="form.globalFilters" border size="small">
        <el-table-column label="字段编码" min-width="150">
          <template #default="{ row }">
            <el-input v-model="row.field" placeholder="如 region" />
          </template>
        </el-table-column>
        <el-table-column label="显示标签" min-width="150">
          <template #default="{ row }">
            <el-input v-model="row.label" placeholder="如 销售大区" />
          </template>
        </el-table-column>
        <el-table-column label="控件类型" width="150">
          <template #default="{ row }">
            <el-select v-model="row.type" style="width: 100%">
              <el-option label="文本模糊匹配" value="text" />
              <el-option label="字典下拉单选" value="select" />
              <el-option label="日期范围" value="date_range" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="关联字典" width="170">
          <template #default="{ row }">
            <el-select v-model="row.dictType" :disabled="row.type !== 'select'" clearable placeholder="请选择字典" style="width: 100%">
              <el-option v-for="dt in dictTypes" :key="dt.code" :label="dt.name" :value="dt.code" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="75" align="center">
          <template #default="{ $index }">
            <el-button link type="danger" icon="Delete" @click="form.globalFilters.splice($index, 1)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button type="primary" @click="filterDialogVisible = false">完成</el-button>
      </template>
    </el-dialog>

    <!-- 整页运行态预览弹窗 -->
    <el-dialog v-model="fullPreviewVisible" title="看板整页实时预览" width="92%" top="4vh" :close-on-press-escape="true" destroy-on-close>
      <DashboardRenderer :preview-spec="toPreviewSpec()" />
    </el-dialog>

    <!-- 发布与授权弹窗 -->
    <el-dialog v-model="publishVisible" title="发布看板并同步菜单授权" width="680px" :close-on-press-escape="true">
      <el-form :model="publishForm" label-width="115px" label-position="left" require-asterisk-position="right">
        <el-form-item label="版本说明">
          <el-input v-model="publishForm.remark" placeholder="请输入本次发布变更说明" />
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
              <el-input v-model="publishForm.menuIcon" placeholder="DataAnalysis" />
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
            <el-checkbox v-for="r in assignableRoles" :key="r.id" :value="r.id" :disabled="r.code === 'SUPER_ADMIN'">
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
                <el-button v-perm="'bi:dashboard:publish'" link type="warning" size="small">回滚此版</el-button>
              </template>
            </el-popconfirm>
          </template>
        </el-table-column>
      </el-table>
    </el-drawer>

    <!-- 复制看板弹窗 -->
    <el-dialog v-model="cloneVisible" title="复制看板" width="520px" :close-on-press-escape="true">
      <el-form :model="cloneForm" label-width="100px" label-position="left" require-asterisk-position="right">
        <el-form-item label="新看板编码" required>
          <el-input v-model="cloneForm.newCode" placeholder="请输入新小写英文编码" />
        </el-form-item>
        <el-form-item label="新看板标题">
          <el-input v-model="cloneForm.newTitle" placeholder="请输入新看板标题" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="cloneVisible = false">关闭</el-button>
        <el-button type="primary" :loading="cloning" @click="confirmClone">确定复制</el-button>
      </template>
    </el-dialog>

    <!-- 导入 JSON 弹窗 -->
    <el-dialog v-model="importVisible" title="导入看板 JSON 配置" width="720px" :close-on-press-escape="true">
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
            placeholder="请粘贴通过「导出 JSON」得到的看板配置内容"
            style="font-family: Consolas, monospace"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="importVisible = false">关闭</el-button>
        <el-button type="primary" :loading="importing" @click="confirmImport">导入并创建草稿</el-button>
      </template>
    </el-dialog>

    <!-- 快照 JSON 预览 -->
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
 * 低代码 BI 看板管理与三栏 12 栅格可视化设计器页面：
 * 左侧 10 类组件库拖拽/点击添加，中间 12 栅格画布拖拽排序与实时真实数据渲染，右侧属性与联动下钻面板，
 * 支持草稿/已发布双态、角色授权、版本历史回滚、复制、JSON 导入导出与深色大屏主题切换。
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
import BiChartWidget from './BiChartWidget.vue'
import DashboardRenderer from './DashboardRenderer.vue'
import {
  biApi,
  type ChartResult,
  type DashboardManageVO,
  type DashboardSaveReq,
  type DashboardSpec,
  type DashboardWidgetType,
  type DatasetOptionVO,
  type KpiResult,
  type PieResult,
  type PublishedReportOptionVO,
  type PublishVersionVO,
  type RoleOptionVO,
  type WidgetSpec
} from './api'

const router = useRouter()
const authStore = useAuthStore()

const loading = ref(false)
const saving = ref(false)
const publishing = ref(false)
const loadingVersions = ref(false)
const cloning = ref(false)
const importing = ref(false)

const rows = ref<DashboardManageVO[]>([])
const total = ref(0)
const datasetOptions = ref<DatasetOptionVO[]>([])
const publishedReports = ref<PublishedReportOptionVO[]>([])
const dictTypes = ref<SysDictType[]>([])
const assignableRoles = ref<RoleOptionVO[]>([])

const query = reactive({
  page: DEFAULT_PAGE,
  size: DEFAULT_PAGE_SIZE,
  keyword: '',
  theme: '',
  status: ''
})

const paletteGroups: Array<{ title: string; items: Array<{ type: DashboardWidgetType; label: string; hint: string }> }> = [
  {
    title: '指标与图表',
    items: [
      { type: 'kpi', label: 'KPI 指标卡', hint: '主/副指标与同环比' },
      { type: 'bar', label: '柱状 / 条形图', hint: '对比与堆叠' },
      { type: 'line', label: '折线 / 面积图', hint: '趋势分析' },
      { type: 'pie', label: '饼图 / 环形图', hint: '结构占比' },
      { type: 'funnel', label: '漏斗图', hint: '转化排行' },
      { type: 'gauge', label: '仪表盘', hint: '目标达成率' }
    ]
  },
  {
    title: '表格与报表',
    items: [
      { type: 'table', label: '汇总表格', hint: '可导出 Excel' },
      { type: 'report', label: '嵌入式报表', hint: '引用已发布报表' }
    ]
  },
  {
    title: '布局与内容',
    items: [
      { type: 'text', label: '文本标题卡', hint: '纯文本说明' },
      { type: 'tabs', label: '多 Tab 容器', hint: '页签分组布局' }
    ]
  }
]

const designerVisible = ref(false)
const editingId = ref<number | null>(null)
const inspectorTab = ref<'widget' | 'board'>('widget')
const selectedWidgetId = ref<string | null>(null)
const boardFormRef = ref<FormInstance>()
const filterDialogVisible = ref(false)
const fullPreviewVisible = ref(false)
const newChildType = ref<DashboardWidgetType | ''>('')
const designerTabMap = reactive<Record<string, string>>({})
const previewDataMap = reactive<Record<string, any>>({})

let dragPaletteType: DashboardWidgetType | null = null
let dragWidgetIndex: number | null = null

const form = reactive<DashboardSaveReq>({
  code: '',
  title: '',
  description: '',
  permission: '',
  theme: 'LIGHT',
  refreshIntervalSeconds: 0,
  mountMenu: true,
  menuIcon: 'DataAnalysis',
  menuOrder: 10,
  globalFilters: [],
  widgets: []
})

const boardRules: FormRules = {
  code: [
    { required: true, message: '请输入看板编码', trigger: 'blur' },
    { pattern: /^[a-z][a-z0-9_]{1,63}$/, message: '仅允许小写字母、数字和下划线，且以字母开头', trigger: 'blur' }
  ],
  title: [{ required: true, message: '请输入看板标题', trigger: 'blur' }]
}

const publishVisible = ref(false)
const publishTargetId = ref(0)
const publishForm = reactive({
  remark: '',
  permission: '',
  mountMenu: true,
  menuIcon: 'DataAnalysis',
  menuOrder: 10,
  authorizedRoleIds: [] as number[]
})

const versionsVisible = ref(false)
const versionTargetId = ref(0)
const versionTargetTitle = ref('')
const versions = ref<PublishVersionVO[]>([])

const cloneVisible = ref(false)
const cloneTargetId = ref(0)
const cloneForm = reactive({ newCode: '', newTitle: '' })

const importVisible = ref(false)
const importForm = reactive({ code: '', title: '', configJson: '' })

const jsonPreviewVisible = ref(false)
const jsonPreviewText = ref('')

function findWidgetById(list: WidgetSpec[], id: string | null): WidgetSpec | null {
  if (!id) return null
  for (const w of list) {
    if (w.id === id) return w
    if (w.type === 'tabs' && w.tabs) {
      for (const p of w.tabs) {
        const found = findWidgetById(p.widgets || [], id)
        if (found) return found
      }
    }
  }
  return null
}

const selectedWidget = computed(() => findWidgetById(form.widgets, selectedWidgetId.value))

const selectedWidgetDataset = computed(() =>
  selectedWidget.value?.dataset
    ? datasetOptions.value.find((d) => d.code === selectedWidget.value?.dataset)
    : undefined
)

function toElSpan(colSpan?: number) {
  return Math.min(24, Math.max(4, (colSpan || 12) * 2))
}

function isChartType(type: string): type is 'bar' | 'line' | 'pie' | 'funnel' | 'gauge' {
  return type === 'bar' || type === 'line' || type === 'pie' || type === 'funnel' || type === 'gauge'
}

function isCrossFilterSupported(type: string) {
  return type === 'bar' || type === 'line' || type === 'pie' || type === 'funnel'
}

function ensureStyle(w: WidgetSpec) {
  if (!w.chartStyle) w.chartStyle = {}
  return w.chartStyle
}

function ensureDrill(w: WidgetSpec) {
  if (!w.drillDown) w.drillDown = { enabled: false, reportCode: '', targetField: '' }
  return w.drillDown
}

function reportTitle(code?: string) {
  if (!code) return '未选择报表'
  return publishedReports.value.find((r) => r.code === code)?.title || code
}

function statusLabel(status: string) {
  if (status === 'PUBLISHED') return '已发布'
  if (status === 'OFFLINE') return '已下线'
  return '草稿'
}

function formatValue(val: unknown, format?: string): string {
  if (val === null || val === undefined || val === '') return '-'
  const num = Number(val)
  if (Number.isNaN(num)) return String(val)
  if (format === 'currency_cny') {
    return `¥${num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
  }
  if (format === 'integer') return Math.round(num).toLocaleString('zh-CN')
  if (format === 'percent') return `${(num * 100).toFixed(2)}%`
  return num.toLocaleString('zh-CN', { maximumFractionDigits: 2 })
}

function currentPaneWidgets(tabWidget: WidgetSpec): WidgetSpec[] {
  const activeId = designerTabMap[tabWidget.id] || tabWidget.tabs?.[0]?.id
  return tabWidget.tabs?.find((p) => p.id === activeId)?.widgets || []
}

function genId(prefix: string) {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`
}

function createDefaultWidget(type: DashboardWidgetType): WidgetSpec {
  const defaultDs = datasetOptions.value[0]
  const firstDim = defaultDs?.dimensions[0]?.field
  const firstMetric = defaultDs?.metrics[0]?.field
  const base: WidgetSpec = {
    id: genId(type),
    type,
    title: paletteGroups.flatMap((g) => g.items).find((i) => i.type === type)?.label || type,
    grid: { colSpan: type === 'kpi' || type === 'gauge' ? 3 : type === 'table' || type === 'tabs' || type === 'report' ? 12 : 6 },
    crossFilterEnabled: isCrossFilterSupported(type),
    chartStyle: { donut: true, smooth: true, stacked: false, horizontal: false, area: false },
    drillDown: { enabled: false, reportCode: '', targetField: '' }
  }
  if (type === 'text') {
    base.textContent = '经营分析看板说明'
    base.textAlign = 'left'
    base.grid.colSpan = 12
    return base
  }
  if (type === 'report') {
    base.reportCode = publishedReports.value[0]?.code || ''
    return base
  }
  if (type === 'tabs') {
    const p1 = { id: genId('tab'), label: '页签 1', widgets: [] as WidgetSpec[] }
    const p2 = { id: genId('tab'), label: '页签 2', widgets: [] as WidgetSpec[] }
    base.tabs = [p1, p2]
    designerTabMap[base.id] = p1.id
    return base
  }
  base.dataset = defaultDs?.code || ''
  if (type === 'kpi') {
    base.metric = firstMetric
    base.compareType = 'NONE'
  } else if (type === 'gauge') {
    base.metric = firstMetric
    base.targetValue = 1
    base.grid.height = 160
  } else if (type === 'pie' || type === 'funnel') {
    base.dimension = firstDim
    base.metric = firstMetric
  } else if (type === 'bar' || type === 'line') {
    base.xAxis = firstDim
    base.series = firstMetric ? [firstMetric] : []
  } else if (type === 'table') {
    base.columns = [
      ...(defaultDs?.dimensions.slice(0, 2).map((d) => d.field) || []),
      ...(defaultDs?.metrics.slice(0, 2).map((m) => m.field) || [])
    ]
    base.exportable = true
  }
  return base
}

async function loadData() {
  loading.value = true
  try {
    const res = await biApi.listDashboardManagePage({
      page: query.page,
      size: query.size,
      keyword: query.keyword.trim() || undefined,
      theme: query.theme || undefined,
      status: query.status || undefined
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

async function loadMeta() {
  const [ds, rpts, dicts] = await Promise.all([
    biApi.listDatasetOptions(),
    biApi.listPublishedReportsForDashboard(),
    systemApi.listDictTypes()
  ])
  datasetOptions.value = ds
  publishedReports.value = rpts
  dictTypes.value = dicts
}

function handleSearch() {
  query.page = DEFAULT_PAGE
  loadData()
}

function handleReset() {
  query.keyword = ''
  query.theme = ''
  query.status = ''
  handleSearch()
}

function resetDesigner() {
  editingId.value = null
  selectedWidgetId.value = null
  inspectorTab.value = 'board'
  Object.keys(previewDataMap).forEach((k) => delete previewDataMap[k])
  Object.assign(form, {
    code: '',
    title: '',
    description: '',
    permission: '',
    theme: 'LIGHT',
    refreshIntervalSeconds: 0,
    mountMenu: true,
    menuIcon: 'DataAnalysis',
    menuOrder: 10,
    globalFilters: [],
    widgets: []
  })
}

async function openCreate() {
  await loadMeta()
  resetDesigner()
  designerVisible.value = true
}

async function openEdit(id: number) {
  await loadMeta()
  resetDesigner()
  const detail = await biApi.getDashboardManageDetail(id)
  editingId.value = id
  Object.assign(form, {
    code: detail.code,
    title: detail.title,
    description: detail.description || '',
    permission: detail.permission,
    theme: detail.theme || 'LIGHT',
    refreshIntervalSeconds: detail.refreshIntervalSeconds || 0,
    mountMenu: detail.mountMenu,
    menuIcon: detail.menuIcon || 'DataAnalysis',
    menuOrder: detail.menuOrder ?? 10,
    globalFilters: detail.globalFilters ? JSON.parse(JSON.stringify(detail.globalFilters)) : [],
    widgets: detail.widgets ? JSON.parse(JSON.stringify(detail.widgets)) : []
  })
  form.widgets.forEach((w) => {
    if (w.type === 'tabs' && w.tabs?.length) {
      designerTabMap[w.id] = w.tabs[0].id
    }
  })
  if (form.widgets.length) {
    selectedWidgetId.value = form.widgets[0].id
    inspectorTab.value = 'widget'
  }
  designerVisible.value = true
  await refreshAllCanvasPreviews()
}

function selectWidget(id: string) {
  selectedWidgetId.value = id
  inspectorTab.value = 'widget'
}

function addWidget(type: DashboardWidgetType) {
  const w = createDefaultWidget(type)
  form.widgets.push(w)
  selectWidget(w.id)
  refreshSinglePreview(w)
}

function onPaletteDragStart(_evt: DragEvent, type: DashboardWidgetType) {
  dragPaletteType = type
  dragWidgetIndex = null
}

function onWidgetDragStart(_evt: DragEvent, idx: number) {
  dragWidgetIndex = idx
  dragPaletteType = null
}

function onCanvasDrop() {
  if (dragPaletteType) {
    addWidget(dragPaletteType)
    dragPaletteType = null
  }
}

function onWidgetDrop(_evt: DragEvent, targetIdx: number) {
  if (dragPaletteType) {
    const w = createDefaultWidget(dragPaletteType)
    form.widgets.splice(targetIdx, 0, w)
    selectWidget(w.id)
    refreshSinglePreview(w)
    dragPaletteType = null
    return
  }
  if (dragWidgetIndex !== null && dragWidgetIndex !== targetIdx) {
    const [moved] = form.widgets.splice(dragWidgetIndex, 1)
    form.widgets.splice(targetIdx, 0, moved)
    dragWidgetIndex = null
  }
}

function moveWidget(idx: number, delta: number) {
  const target = idx + delta
  if (target < 0 || target >= form.widgets.length) return
  const [item] = form.widgets.splice(idx, 1)
  form.widgets.splice(target, 0, item)
}

function duplicateWidget(idx: number) {
  const cloned = JSON.parse(JSON.stringify(form.widgets[idx])) as WidgetSpec
  cloned.id = genId(cloned.type)
  cloned.title = `${cloned.title} 副本`
  form.widgets.splice(idx + 1, 0, cloned)
  selectWidget(cloned.id)
  refreshSinglePreview(cloned)
}

function removeWidget(idx: number) {
  const removed = form.widgets[idx]
  form.widgets.splice(idx, 1)
  if (selectedWidgetId.value === removed.id) {
    selectedWidgetId.value = form.widgets[0]?.id || null
  }
}

function handleCanvasWidgetCmd(cmd: string, idx: number) {
  if (cmd === 'up') moveWidget(idx, -1)
  else if (cmd === 'down') moveWidget(idx, 1)
  else if (cmd === 'dup') duplicateWidget(idx)
  else if (cmd === 'del') removeWidget(idx)
}

function addTabPane(tabWidget: WidgetSpec) {
  if (!tabWidget.tabs) tabWidget.tabs = []
  const pane = { id: genId('tab'), label: `页签 ${tabWidget.tabs.length + 1}`, widgets: [] }
  tabWidget.tabs.push(pane)
  designerTabMap[tabWidget.id] = pane.id
}

function removeTabPane(tabWidget: WidgetSpec, idx: number) {
  tabWidget.tabs?.splice(idx, 1)
}

function addChildToActivePane(tabWidget: WidgetSpec) {
  if (!newChildType.value || !tabWidget.tabs?.length) return
  const activeId = designerTabMap[tabWidget.id] || tabWidget.tabs[0].id
  const pane = tabWidget.tabs.find((p) => p.id === activeId) || tabWidget.tabs[0]
  if (!pane.widgets) pane.widgets = []
  const child = createDefaultWidget(newChildType.value)
  pane.widgets.push(child)
  selectWidget(child.id)
  newChildType.value = ''
}

function onWidgetDatasetChange() {
  const w = selectedWidget.value
  const ds = selectedWidgetDataset.value
  if (!w || !ds) return
  w.metric = ds.metrics[0]?.field
  w.subMetric = undefined
  w.dimension = ds.dimensions[0]?.field
  w.xAxis = ds.dimensions[0]?.field
  w.series = ds.metrics[0] ? [ds.metrics[0].field] : []
  w.columns = [...ds.dimensions.slice(0, 2).map((d) => d.field), ...ds.metrics.slice(0, 2).map((m) => m.field)]
  refreshSinglePreview(w)
}

async function refreshSinglePreview(w: WidgetSpec) {
  if (w.type === 'text' || w.type === 'report' || w.type === 'tabs' || !w.dataset) return
  try {
    previewDataMap[w.id] = await biApi.previewDashboardWidget(w, {})
  } catch {
    // 忽略编辑中间态缺失字段时的预览报错
  }
}

async function refreshAllCanvasPreviews() {
  await Promise.all(form.widgets.map((w) => refreshSinglePreview(w)))
}

function toPreviewSpec(): DashboardSpec {
  return {
    code: form.code || 'preview_dashboard',
    title: form.title || '预览看板',
    description: form.description,
    permission: form.permission || 'bi:sales:view',
    theme: form.theme,
    refreshIntervalSeconds: form.refreshIntervalSeconds,
    globalFilters: form.globalFilters,
    widgets: form.widgets
  }
}

function openFullPreview() {
  fullPreviewVisible.value = true
}

async function saveDraft() {
  const valid = await boardFormRef.value?.validate().catch(() => false)
  if (!valid) {
    inspectorTab.value = 'board'
    uiNotify.warn('请完善右侧「看板设置」中的必填信息')
    return
  }
  saving.value = true
  try {
    const payload: DashboardSaveReq = {
      ...form,
      code: form.code.trim().toLowerCase(),
      title: form.title.trim(),
      permission: form.permission.trim() || `bi:dashboard:${form.code.trim().toLowerCase()}`
    }
    if (editingId.value) {
      await biApi.updateDashboard(editingId.value, payload)
      uiNotify.success('看板草稿已保存')
    } else {
      const created = await biApi.createDashboard(payload)
      editingId.value = created.id
      uiNotify.success('看板草稿已创建')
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

async function handleRowCommand(cmd: string, row: DashboardManageVO) {
  if (cmd === 'view') {
    router.push(`/bi/view/${row.code}`)
    return
  }
  if (cmd === 'publish') {
    const [detail, roles] = await Promise.all([biApi.getDashboardManageDetail(row.id), biApi.listDashboardRoles()])
    assignableRoles.value = roles
    publishTargetId.value = row.id
    publishForm.remark = ''
    publishForm.permission = detail.permission
    publishForm.mountMenu = detail.mountMenu
    publishForm.menuIcon = detail.menuIcon || 'DataAnalysis'
    publishForm.menuOrder = detail.menuOrder ?? 10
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
      versions.value = await biApi.listDashboardVersions(row.id)
    } finally {
      loadingVersions.value = false
    }
    return
  }
  if (cmd === 'offline') {
    await ElMessageBox.confirm(`确定下线看板「${row.title}」？下线后将从数据分析目录移除。`, '下线确认', {
      type: 'warning',
      confirmButtonText: '确定下线',
      cancelButtonText: '取消'
    })
    await biApi.offlineDashboard(row.id)
    uiNotify.success('看板已下线')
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
    const jsonText = await biApi.exportDashboardJson(row.id)
    const blob = new Blob([jsonText], { type: 'application/json;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `${row.code}.dashboard.json`
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)
    URL.revokeObjectURL(url)
    return
  }
  if (cmd === 'delete') {
    await ElMessageBox.confirm(`确定删除看板「${row.title} (${row.code})」？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确定删除',
      cancelButtonText: '取消'
    })
    await biApi.deleteDashboard(row.id)
    uiNotify.success('看板已删除')
    await Promise.all([loadData(), refreshUserMenus()])
  }
}

async function confirmPublish() {
  publishing.value = true
  try {
    await biApi.publishDashboard(publishTargetId.value, {
      remark: publishForm.remark,
      mountMenu: publishForm.mountMenu,
      menuIcon: publishForm.menuIcon,
      menuOrder: publishForm.menuOrder,
      permission: publishForm.permission,
      authorizedRoleIds: publishForm.authorizedRoleIds
    })
    uiNotify.success('看板发布成功，菜单与权限已实时生效')
    publishVisible.value = false
    await Promise.all([loadData(), refreshUserMenus()])
  } finally {
    publishing.value = false
  }
}

async function handleRollback(versionNo: number) {
  await biApi.rollbackDashboard(versionTargetId.value, versionNo)
  uiNotify.success(`已成功回滚至历史版本 v${versionNo}`)
  versions.value = await biApi.listDashboardVersions(versionTargetId.value)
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
    await biApi.cloneDashboard(cloneTargetId.value, cloneForm)
    uiNotify.success('看板复制成功')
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
    await biApi.importDashboardJson(importForm)
    uiNotify.success('看板 JSON 导入成功')
    importVisible.value = false
    await loadData()
  } finally {
    importing.value = false
  }
}

onMounted(loadData)
</script>

<style scoped>
.designer-topbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-bottom: 12px;
  border-bottom: 1px solid #e2e8f0;
  margin-bottom: 12px;
}

.designer-topbar-left,
.designer-topbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.designer-badge {
  font-weight: 600;
  font-size: 13px;
  color: #334155;
  background: #f1f5f9;
  padding: 4px 10px;
  border-radius: 6px;
}

.designer-body {
  display: flex;
  gap: 12px;
  height: calc(100vh - 150px);
  min-height: 540px;
}

.designer-palette {
  width: 178px;
  flex-shrink: 0;
  overflow-y: auto;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px;
  background: #f8fafc;
}

.palette-group {
  margin-bottom: 14px;
}

.palette-group-title {
  font-size: 12px;
  font-weight: 600;
  color: #64748b;
  margin-bottom: 8px;
}

.palette-item {
  padding: 8px 10px;
  margin-bottom: 6px;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  cursor: grab;
  transition: all 0.15s ease;
}

.palette-item:hover {
  border-color: #3b82f6;
  background: #eff6ff;
}

.palette-item-label {
  display: block;
  font-size: 13px;
  font-weight: 600;
  color: #0f172a;
}

.palette-item-sub {
  display: block;
  font-size: 11px;
  color: #64748b;
  margin-top: 2px;
}

.designer-canvas {
  flex: 1;
  overflow-y: auto;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 12px;
}

.canvas-light {
  background: #f1f5f9;
}

.canvas-dark {
  background: linear-gradient(135deg, #0b1120 0%, #0f172a 60%, #172554 100%);
}

.canvas-widget {
  background: #fff;
  border: 2px solid transparent;
  border-radius: 8px;
  padding: 10px;
  cursor: move;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.06);
}

.canvas-dark .canvas-widget {
  background: rgba(15, 23, 42, 0.9);
  color: #e2e8f0;
  border-color: rgba(56, 189, 248, 0.2);
}

.canvas-dark :deep(.el-select__wrapper) {
  background-color: rgba(30, 41, 59, 0.92);
  box-shadow: 0 0 0 1px rgba(148, 163, 184, 0.35) inset;
}

.canvas-dark :deep(.el-select__selected-item),
.canvas-dark :deep(.el-select__caret) {
  color: #e2e8f0;
}

.canvas-dark :deep(.el-button.is-link) {
  color: #cbd5e1;
}

.canvas-dark :deep(.el-button.is-link:hover) {
  color: #38bdf8;
}

.canvas-dark .canvas-kpi-label {
  color: #94a3b8;
}

.canvas-dark .canvas-placeholder {
  color: #cbd5e1;
  background: rgba(30, 41, 59, 0.72);
}

.canvas-dark .canvas-nested-chip {
  border-color: rgba(148, 163, 184, 0.35);
  color: #e2e8f0;
  background: rgba(30, 41, 59, 0.55);
}

.canvas-dark :deep(.el-empty__description p) {
  color: #94a3b8;
}

.canvas-widget.is-selected {
  border-color: #3b82f6;
}

.canvas-widget-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  flex-wrap: wrap;
}

.canvas-widget-title {
  font-weight: 600;
  font-size: 13px;
}

.canvas-widget-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.canvas-kpi {
  padding: 16px 6px;
}

.canvas-kpi-val {
  font-size: clamp(16px, 1.35vw, 22px);
  font-weight: 700;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.canvas-dark .canvas-kpi-val {
  color: #38bdf8;
}

.canvas-kpi-label {
  font-size: 12px;
  color: #64748b;
  margin-top: 4px;
}

.canvas-text {
  padding: 14px 8px;
  font-size: 14px;
  white-space: pre-wrap;
}

.canvas-placeholder {
  padding: 28px 12px;
  text-align: center;
  color: #64748b;
  font-size: 13px;
  background: rgba(148, 163, 184, 0.12);
  border-radius: 6px;
}

.canvas-tabs-header {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.canvas-nested-chip {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 10px;
  border: 1px dashed #cbd5e1;
  border-radius: 6px;
  cursor: pointer;
  font-size: 12px;
}

.canvas-nested-chip.is-selected {
  border-color: #3b82f6;
  background: rgba(59, 130, 246, 0.08);
}

.designer-inspector {
  width: 295px;
  flex-shrink: 0;
  overflow-y: auto;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px 12px;
  background: #fff;
}

.tab-editor-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 8px;
}
</style>
