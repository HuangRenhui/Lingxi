<template>
  <div class="admin-page">
    <PageHeader
      title="敏感词库"
      description="维护发布内容时参与校验的敏感词，支持分类、级别与批量导入。"
      flush
    >
      <el-button round type="primary" @click="openWord">
        <el-icon><Plus /></el-icon>
        添加敏感词
      </el-button>
    </PageHeader>

    <section class="stat-grid">
      <StatCard label="敏感词总数" :value="stats.total" icon="Document" hint="含已启用与已停用" />
      <StatCard label="已启用" :value="stats.enabled" icon="Select" hint="发布内容时参与校验" />
      <StatCard label="已停用" :value="stats.disabled" icon="CircleClose" hint="暂不参与校验" />
      <StatCard label="累计命中" :value="stats.hits" icon="Warning" hint="所有词条的拦截次数合计" />
    </section>

    <section class="filters panel">
      <el-input v-model="wordKeyword" class="filter-search" placeholder="搜索敏感词或分类" clearable>
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-select v-model="wordCategory" class="filter-item">
        <el-option label="全部分类" value="all" />
        <el-option v-for="item in categories" :key="item" :label="item" :value="item" />
      </el-select>
      <el-button round @click="importVisible = true">批量导入</el-button>
      <span class="filter-action muted">共 {{ filteredWords.length }} 条</span>
    </section>

    <section class="panel table-panel">
      <el-table v-loading="wordLoading" :data="pagedWords" size="small">
        <el-table-column prop="word" label="敏感词" min-width="180">
          <template #default="{ row }">
            <span class="word">{{ row.word }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="category" label="分类" width="110" />
        <el-table-column label="级别" width="100">
          <template #default="{ row }">
            <el-tag :type="row.level === '高' ? 'danger' : 'warning'" size="small" effect="plain">
              {{ row.level }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="hits" label="命中次数" width="110" />
        <el-table-column prop="createdAt" label="添加时间" width="150" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-switch v-model="row.enabled" @change="toggleWord(row)" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90">
          <template #default="{ row }">
            <el-button link type="danger" size="small" @click="removeWord(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="table-empty">没有匹配的敏感词</div>
        </template>
      </el-table>
      <TablePager v-model:page="wordPage" :total="filteredWords.length" />
    </section>

    <el-dialog v-model="wordVisible" title="添加敏感词" width="460px">
      <el-form label-position="top">
        <el-form-item label="敏感词（每行一个）">
          <el-input v-model="wordForm.words" type="textarea" :rows="4" placeholder="支持一次添加多个，换行分隔" />
        </el-form-item>
        <div class="form-row">
          <el-form-item label="分类">
            <el-select v-model="wordForm.category">
              <el-option v-for="item in categories" :key="item" :label="item" :value="item" />
            </el-select>
          </el-form-item>
          <el-form-item label="级别">
            <el-select v-model="wordForm.level">
              <el-option label="高" value="高" />
              <el-option label="中" value="中" />
              <el-option label="低" value="低" />
            </el-select>
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button round @click="wordVisible = false">取消</el-button>
        <el-button round type="primary" :loading="wordSubmitting" @click="addWords">确认添加</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importVisible" title="批量导入敏感词" width="460px">
      <el-input
        v-model="importText"
        type="textarea"
        :rows="8"
        placeholder="每行一条，格式：敏感词,分类,级别（逗号分隔，分类与级别可省略）"
      />
      <template #footer>
        <el-button round @click="importVisible = false">取消</el-button>
        <el-button round type="primary" :loading="wordSubmitting" @click="doImport">开始导入</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import dayjs from 'dayjs'
import PageHeader from '@/components/PageHeader.vue'
import StatCard from '@/components/StatCard.vue'
import TablePager from '@/components/TablePager.vue'
import { loadSensitiveWords, saveSensitiveWords } from '@/mock/admin-extra'
import {
  createAdminSensitiveWords,
  deleteAdminSensitiveWord,
  listAdminSensitiveWords,
  updateAdminSensitiveWord
} from '@/api/adminSensitiveWord'
import { fetchAllPages } from '@/utils/pagination'

const words = ref([])
const wordDemoMode = ref(false)
const wordLoading = ref(false)
const wordSubmitting = ref(false)
const wordKeyword = ref('')
const wordCategory = ref('all')
const wordVisible = ref(false)
const importVisible = ref(false)
const importText = ref('')
const wordPage = ref(1)
const pageSize = 10

const wordForm = reactive({ words: '', category: '交易', level: '中' })
const categories = ['交易', '暴力', '政治', '违法', '隐私', '色情', '其他']

/**
 * 加载敏感词库：优先服务端，后端不可用时在开发环境下回退本地演示数据。
 * 词库必须落在服务端，否则换设备/清缓存后会丢失。
 */
async function loadWords() {
  wordLoading.value = true
  try {
    const page = await fetchAllPages(params => listAdminSensitiveWords(params))
    if (page) {
      words.value = page.list.map(item => ({ ...item, enabled: item.enabled === true }))
      wordDemoMode.value = false
      if (page.truncated) {
        ElMessage.warning('敏感词超过 1000 条，仅加载前 1000 条')
      }
    } else if (import.meta.env.DEV) {
      words.value = loadSensitiveWords()
      wordDemoMode.value = true
    } else {
      words.value = []
      wordDemoMode.value = false
    }
  } catch (error) {
    words.value = import.meta.env.DEV ? loadSensitiveWords() : []
    wordDemoMode.value = import.meta.env.DEV
  } finally {
    wordLoading.value = false
  }
}

onMounted(() => {
  loadWords()
})

const stats = computed(() => {
  const total = words.value.length
  const enabled = words.value.filter(item => item.enabled === true).length
  const hits = words.value.reduce((sum, item) => sum + (Number(item.hits) || 0), 0)
  return {
    total,
    enabled,
    disabled: total - enabled,
    hits
  }
})

const filteredWords = computed(() => {
  const text = wordKeyword.value.trim().toLowerCase()
  return words.value.filter(item => {
    const matchKeyword = !text || `${item.word}${item.category}`.toLowerCase().includes(text)
    const matchCategory = wordCategory.value === 'all' || item.category === wordCategory.value
    return matchKeyword && matchCategory
  })
})

const pagedWords = computed(() =>
  filteredWords.value.slice((wordPage.value - 1) * pageSize, wordPage.value * pageSize)
)

watch([wordKeyword, wordCategory], () => {
  wordPage.value = 1
})

async function toggleWord(row) {
  const next = row.enabled === true
  if (wordDemoMode.value) {
    saveSensitiveWords(words.value)
    ElMessage.success(next ? '敏感词已启用' : '敏感词已停用')
    return
  }
  try {
    await updateAdminSensitiveWord(row.id, { enabled: next })
    ElMessage.success(next ? '敏感词已启用' : '敏感词已停用')
  } catch (error) {
    // 失败时回滚开关，避免界面状态与后端不一致
    row.enabled = !next
  }
}

async function removeWord(row) {
  try {
    await ElMessageBox.confirm(`确认删除敏感词「${row.word}」？`, '删除敏感词', { type: 'warning' })
  } catch (error) {
    return
  }
  if (wordDemoMode.value) {
    words.value = words.value.filter(item => item.id !== row.id)
    saveSensitiveWords(words.value)
    ElMessage.success('已删除')
    return
  }
  try {
    await deleteAdminSensitiveWord(row.id)
    await loadWords()
    ElMessage.success('已删除')
  } catch (error) {
    // 请求层已统一提示错误
  }
}

function openWord() {
  wordForm.words = ''
  wordForm.category = '交易'
  wordForm.level = '中'
  wordVisible.value = true
}

async function addWords() {
  if (wordSubmitting.value) return
  const list = wordForm.words
    .split('\n')
    .map(item => item.trim())
    .filter(Boolean)
  if (!list.length) {
    ElMessage.warning('请至少输入一个敏感词')
    return
  }
  if (wordDemoMode.value) {
    const created = list.map((word, index) => ({
      id: `sw-${Date.now()}-${index}`,
      word,
      category: wordForm.category,
      level: wordForm.level,
      hits: 0,
      enabled: true,
      createdAt: dayjs().format('YYYY-MM-DD HH:mm')
    }))
    words.value = [...created, ...words.value]
    saveSensitiveWords(words.value)
    wordVisible.value = false
    ElMessage.success(`已添加 ${created.length} 个敏感词`)
    return
  }
  wordSubmitting.value = true
  try {
    const created = await createAdminSensitiveWords({
      words: list,
      category: wordForm.category,
      level: wordForm.level
    })
    await loadWords()
    wordVisible.value = false
    ElMessage.success(`已添加 ${Array.isArray(created) ? created.length : list.length} 个敏感词`)
  } catch (error) {
    // 请求层已统一提示错误
  } finally {
    wordSubmitting.value = false
  }
}

async function doImport() {
  if (wordSubmitting.value) return
  const lines = importText.value
    .split('\n')
    .map(item => item.trim())
    .filter(Boolean)
  if (!lines.length) {
    ElMessage.warning('请粘贴需要导入的内容')
    return
  }
  // 后端按「分类 + 级别」批量写入，这里先按这两个维度分组
  const groups = new Map()
  for (const line of lines) {
    const [word, category, level] = line.split(/[,，]/).map(item => item?.trim())
    if (!word) continue
    const resolvedCategory = categories.includes(category) ? category : '其他'
    const resolvedLevel = ['高', '中', '低'].includes(level) ? level : '中'
    const key = `${resolvedCategory}|${resolvedLevel}`
    if (!groups.has(key)) {
      groups.set(key, { category: resolvedCategory, level: resolvedLevel, words: [] })
    }
    groups.get(key).words.push(word)
  }
  if (!groups.size) {
    ElMessage.warning('没有解析到有效的敏感词')
    return
  }

  if (wordDemoMode.value) {
    const created = []
    let index = 0
    for (const group of groups.values()) {
      for (const word of group.words) {
        created.push({
          id: `sw-${Date.now()}-${index++}`,
          word,
          category: group.category,
          level: group.level,
          hits: 0,
          enabled: true,
          createdAt: dayjs().format('YYYY-MM-DD HH:mm')
        })
      }
    }
    words.value = [...created, ...words.value]
    saveSensitiveWords(words.value)
    importVisible.value = false
    importText.value = ''
    ElMessage.success(`已导入 ${created.length} 个敏感词`)
    return
  }

  wordSubmitting.value = true
  try {
    let total = 0
    for (const group of groups.values()) {
      const created = await createAdminSensitiveWords(group)
      total += Array.isArray(created) ? created.length : group.words.length
    }
    await loadWords()
    importVisible.value = false
    importText.value = ''
    ElMessage.success(`已导入 ${total} 个敏感词`)
  } catch (error) {
    // 请求层已统一提示错误；已成功的分组会在列表中体现，可重新导入剩余部分
  } finally {
    wordSubmitting.value = false
  }
}
</script>

<style scoped>
.word {
  font-family: "JetBrains Mono", Consolas, monospace;
  font-size: 12px;
  color: #f0b3b3;
}

.table-panel {
  padding: 8px 20px 10px;
}

.table-empty {
  padding: 30px 0;
  color: var(--app-muted);
  font-size: 12px;
}

.form-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}
</style>
