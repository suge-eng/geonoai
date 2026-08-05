const { createApp, ref, computed } = Vue

createApp({
    data() {
        return {
            activeTab: 'list',
            submitMode: 'manual',
            searchProject: '',
            searchKeyword: '',
            taskForm: {
                title: '',
                aiPlatforms: [],
                questionsText: '',
                brandName: '',
                competitors: ['', '', '', '', ''],
                executionFrequency: 'single',
                retryOnFailure: false
            },
            selectedFile: null,
            isDragOver: false,
            aiPlatforms: [
                { value: 'doubao', label: '豆包' },
                { value: 'doubao_app', label: '豆包APP' },
                { value: 'deepseek', label: 'DeepSeek' },
                { value: 'deepseek_app', label: 'DeepSeek APP' },
                { value: 'qianwen', label: '通义千问' },
                { value: 'qianwen_app', label: '通义千问 APP' },
                { value: 'tencent', label: '腾讯元宝' },
                { value: 'tencent_app', label: '腾讯元宝APP' },
                { value: 'kimi', label: 'Kimi' },
                { value: 'kimi_app', label: 'Kimi APP' },
                { value: 'wenxin', label: '文心一言' },
                { value: 'wenxin_app', label: '文心一言APP' }
            ],
            frequencies: [
                { value: 'single', label: '单次' },
                { value: 'daily', label: '每天' },
                { value: 'weekly', label: '每周' }
            ],
            taskList: [],
            selectedTask: null,
            taskResults: [],
            progress: { total: 0, completed: 0, percentage: 0 },
            isSubmitting: false,
            isRetrying: false,
            toast: { show: false, message: '', type: 'success' },
            progressInterval: null,
            resultInterval: null,
            imageModal: { show: false, url: '', index: 0 },
            qaModal: { show: false, data: {} },
            screenshotModal: { show: false, data: {} },
            networkModal: { show: false, data: {} },
            currentView: 'list',
            showReport: false,
            reportLoading: false,
            reportData: {},
            reportPeriod: 'all',
            activeChartTab: '',
            chartRefs: {}
        }
    },
    computed: {
        canSubmit() {
            if (this.submitMode === 'manual') {
                return this.taskForm.title.trim() &&
                       this.taskForm.aiPlatforms.length > 0 &&
                       this.taskForm.questionsText.trim() &&
                       this.taskForm.brandName.trim()
            } else {
                return this.taskForm.title.trim() &&
                       this.taskForm.aiPlatforms.length > 0 &&
                       this.selectedFile &&
                       this.taskForm.brandName.trim()
            }
        }
    },
    mounted() {
        this.loadTaskList()
    },
    watch: {
        'reportData.exposureMetrics': {
            handler() {
                if (this.currentView === 'report' && !this.reportLoading) {
                    this.$nextTick(() => {
                        setTimeout(() => {
                            this.renderExposureRings()
                        }, 200)
                    })
                }
            },
            deep: true
        }
    },
    beforeUnmount() {
        if (this.progressInterval) clearInterval(this.progressInterval)
        if (this.resultInterval) clearInterval(this.resultInterval)
    },
    methods: {
        async createTask() {
            if (!this.canSubmit) return
            this.isSubmitting = true
            try {
                const competitors = this.taskForm.competitors.filter(c => c.trim())

                if (this.submitMode === 'manual') {
                    const questions = this.taskForm.questionsText.split('\n').filter(q => q.trim())
                    await axios.post('/api/task/create', {
                        aiPlatforms: this.taskForm.aiPlatforms,
                        questions: questions,
                        title: this.taskForm.title,
                        brandName: this.taskForm.brandName,
                        competitors: competitors,
                        executionFrequency: this.taskForm.executionFrequency,
                        retryOnFailure: this.taskForm.retryOnFailure,
                        scope: 'LOCAL'
                    })
                } else {
                    const formData = new FormData()
                    formData.append('file', this.selectedFile)
                    this.taskForm.aiPlatforms.forEach(platform => {
                        formData.append('aiPlatforms', platform)
                    })
                    formData.append('title', this.taskForm.title)
                    formData.append('brandName', this.taskForm.brandName)
                    competitors.forEach(c => {
                        formData.append('competitors', c)
                    })
                    formData.append('executionFrequency', this.taskForm.executionFrequency)
                    formData.append('retryOnFailure', this.taskForm.retryOnFailure)
                    formData.append('scope', 'LOCAL')

                    await axios.post('/api/task/create/excel', formData, {
                        headers: {
                            'Content-Type': 'multipart/form-data'
                        }
                    })
                }

                this.showToast('任务创建成功', 'success')
                this.resetForm()
                this.activeTab = 'list'
                this.loadTaskList()
            } catch (error) {
                this.showToast(error.response?.data?.message || '创建失败', 'error')
            } finally {
                this.isSubmitting = false
            }
        },

        async submitTask(task) {
            this.isSubmitting = true
            try {
                await axios.post(`/api/task/${task.taskNo}/submit`, {
                    executionFrequency: task.executionFrequency || 'single',
                    retryOnFailure: task.retryOnFailure || false
                })
                this.showToast('任务已提交', 'success')
                this.loadTaskList()
            } catch (error) {
                this.showToast(error.response?.data?.message || '提交失败', 'error')
            } finally {
                this.isSubmitting = false
            }
        },

        async deleteTask(task) {
            if (!confirm(`确定要删除任务「${task.title || '未命名任务'}」吗？`)) return
            try {
                await axios.delete(`/api/task/${task.taskNo}`)
                this.showToast('任务已删除', 'success')
                this.loadTaskList()
            } catch (error) {
                this.showToast(error.response?.data?.message || '删除失败', 'error')
            }
        },

        async submitTaskAgain(task) {
            this.isSubmitting = true
            try {
                await axios.post(`/api/task/${task.taskNo}/retry/all`)
                this.showToast('任务已重新提交', 'success')
                this.loadTaskList()
            } catch (error) {
                this.showToast(error.response?.data?.message || '提交失败', 'error')
            } finally {
                this.isSubmitting = false
            }
        },

        resetForm() {
            this.taskForm = {
                title: '',
                aiPlatforms: [],
                questionsText: '',
                brandName: '',
                competitors: ['', '', '', '', ''],
                executionFrequency: 'single',
                retryOnFailure: false
            }
            this.selectedFile = null
        },

        triggerFileInput() {
            this.$refs.fileInput.click()
        },

        handleFileSelect(event) {
            const file = event.target.files[0]
            if (file) {
                this.validateAndSetFile(file)
            }
        },

        handleDrop(event) {
            this.isDragOver = false
            const file = event.dataTransfer.files[0]
            if (file) {
                this.validateAndSetFile(file)
            }
        },

        validateAndSetFile(file) {
            const validExtensions = ['.xlsx', '.xls']
            const extension = file.name.toLowerCase().substring(file.name.lastIndexOf('.'))
            if (!validExtensions.includes(extension)) {
                this.showToast('请上传有效的Excel文件（.xlsx或.xls）', 'error')
                return
            }
            this.selectedFile = file
        },

        clearFile() {
            this.selectedFile = null
            if (this.$refs.fileInput) {
                this.$refs.fileInput.value = ''
            }
        },

        formatFileSize(bytes) {
            if (bytes < 1024) return bytes + ' B'
            if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB'
            return (bytes / (1024 * 1024)).toFixed(1) + ' MB'
        },

        async stopTask(task) {
            try {
                await axios.post(`/api/task/${task.taskNo}/stop`)
                this.showToast('任务已终止', 'success')
                this.loadTaskList()
            } catch (error) {
                this.showToast(error.response?.data?.message || '终止失败', 'error')
            }
        },

        searchTasks() {
            this.loadTaskList()
        },

        async loadTaskList() {
            try {
                const res = await axios.get('/api/task/list')
                this.taskList = res.data.data || []
            } catch (error) {
                console.error('加载任务列表失败', error)
                this.showToast(error.response?.data?.message || '加载任务列表失败', 'error')
            }
        },

        async selectTask(task) {
            this.selectedTask = task
            this.currentView = 'detail'
            this.progress = { total: 0, completed: 0, percentage: 0 }
            await this.loadProgress()
            await this.loadResults()

            if (this.progressInterval) clearInterval(this.progressInterval)
            if (this.resultInterval) clearInterval(this.resultInterval)

            if (task.status === 'RUNNING' || task.status === 'PENDING' || task.status === 'PROCESSING') {
                this.progressInterval = setInterval(() => this.loadProgress(), 2000)
                this.resultInterval = setInterval(() => this.loadResults(), 3000)
            }
        },

        closeDetail() {
            if (this.progressInterval) clearInterval(this.progressInterval)
            if (this.resultInterval) clearInterval(this.resultInterval)
            this.selectedTask = null
            this.taskResults = []
            this.currentView = 'list'
        },

        async loadProgress() {
            if (!this.selectedTask) return
            try {
                const res = await axios.get(`/api/task/${this.selectedTask.taskNo}/progress`)
                const data = res.data.data
                this.progress = {
                    total: data.totalCount || 0,
                    completed: data.completedCount || 0,
                    failed: data.failedCount || 0,
                    percentage: data.percentage || 0
                }
            } catch (error) {
                console.error('加载进度失败', error)
                this.progress = {
                    total: this.selectedTask.totalCount,
                    completed: this.selectedTask.completedCount,
                    failed: 0,
                    percentage: this.selectedTask.totalCount > 0 ? this.selectedTask.completedCount / this.selectedTask.totalCount * 100 : 0
                }
            }
        },

        async loadResults() {
            if (!this.selectedTask) return
            try {
                const res = await axios.get(`/api/task/${this.selectedTask.taskNo}/results`)
                this.taskResults = res.data.data || []
            } catch (error) {
                console.error('加载结果失败', error)
                this.showToast(error.response?.data?.message || '加载结果失败', 'error')
            }
        },

        getStatusClass(status) {
            const classes = {
                'PENDING': 'status-pending',
                'PROCESSING': 'status-processing',
                'RUNNING': 'status-running',
                'COMPLETED': 'status-completed',
                'FAILED': 'status-failed',
                'PARTIAL_FAILED': 'status-partial-failed'
            }
            return classes[status] || 'status-pending'
        },

        getStatusText(status) {
            const texts = {
                'PENDING': '待处理',
                'PROCESSING': '处理中',
                'RUNNING': '执行中',
                'COMPLETED': '已完成',
                'FAILED': '失败',
                'PARTIAL_FAILED': '部分失败'
            }
            return texts[status] || status
        },

        getQueryStatusClass(status) {
            const classes = {
                'SUCCESS': 'query-status-completed',
                'PENDING': 'query-status-pending',
                'RUNNING': 'query-status-running',
                'FAILED': 'query-status-failed',
                'TIMEOUT': 'query-status-failed'
            }
            return classes[status] || 'query-status-pending'
        },

        getQueryStatusText(status) {
            const texts = {
                'SUCCESS': '已完成',
                'PENDING': '待开始',
                'RUNNING': '执行中',
                'FAILED': '失败',
                'TIMEOUT': '超时'
            }
            return texts[status] || status
        },

        getFrequencyText(freq) {
            const texts = {
                'single': '单次',
                'daily': '每天',
                'weekly': '每周'
            }
            return texts[freq] || freq
        },

        async retryAllTasks() {
            if (!this.selectedTask) return
            this.isRetrying = true
            try {
                await axios.post(`/api/task/${this.selectedTask.taskNo}/retry/all`)
                this.showToast('所有任务已重新调度', 'success')
                this.selectedTask.status = 'PROCESSING'
                this.taskResults.forEach(r => {
                    r.status = 'PENDING'
                    r.errorMsg = null
                    r.answerText = null
                    r.screenshotUrls = []
                })
                if (this.progressInterval) clearInterval(this.progressInterval)
                if (this.resultInterval) clearInterval(this.resultInterval)
                this.progressInterval = setInterval(() => this.loadProgress(), 2000)
                this.resultInterval = setInterval(() => this.loadResults(), 3000)
            } catch (error) {
                this.showToast(error.response?.data?.message || '重试失败', 'error')
            } finally {
                this.isRetrying = false
            }
        },

        async retrySingleResult(taskResultId) {
            this.isRetrying = true
            try {
                await axios.post(`/api/task/result/${taskResultId}/retry`)
                this.showToast('任务已重新调度', 'success')
                const result = this.taskResults.find(r => r.id === taskResultId)
                if (result) {
                    result.status = 'PENDING'
                    result.errorMsg = null
                }
                if (this.selectedTask.status !== 'PROCESSING') {
                    this.selectedTask.status = 'PROCESSING'
                }
                if (this.progressInterval) clearInterval(this.progressInterval)
                if (this.resultInterval) clearInterval(this.resultInterval)
                this.progressInterval = setInterval(() => this.loadProgress(), 2000)
                this.resultInterval = setInterval(() => this.loadResults(), 3000)
            } catch (error) {
                this.showToast(error.response?.data?.message || '重试失败', 'error')
            } finally {
                this.isRetrying = false
            }
        },

        openQAModal(result) {
            this.qaModal = { show: true, data: result }
        },

        openRankingModal(result) {
            this.showToast('排名功能开发中', 'success')
        },

        openScreenshotModal(result) {
            this.screenshotModal = { show: true, data: result }
        },

        openNetworkModal(result) {
            let sources = []
            if (result.sourceInfo) {
                try {
                    const sourceData = JSON.parse(result.sourceInfo)
                    if (Array.isArray(sourceData)) {
                        sources = sourceData.map((item, index) => ({
                            index: index + 1,
                            title: item[0] || '-',
                            url: item[1] || '-',
                            siteName: this.extractSiteName(item[1]),
                            author: '-',
                            publishTime: '-'
                        }))
                    }
                } catch (e) {
                    console.error('解析sourceInfo失败:', e)
                }
            }
            this.networkModal = { show: true, data: { sources } }
        },
        
        extractSiteName(url) {
            if (!url) return '-'
            try {
                const urlObj = new URL(url)
                const hostname = urlObj.hostname
                return hostname.startsWith('www.') ? hostname.slice(4) : hostname
            } catch (e) {
                return '-'
            }
        },

        openSourcesModal(result) {
            this.showToast('引用源功能开发中', 'success')
        },

        showToast(message, type) {
            this.toast = { show: true, message, type }
            setTimeout(() => {
                this.toast.show = false
            }, 3000)
        },

        openImageModal(url, index) {
            this.imageModal = { show: true, url: url, index: index }
        },

        closeImageModal() {
            this.imageModal.show = false
        },

        async openReportDirect(task) {
            this.selectedTask = task
            this.currentView = 'report'
            await this.loadReport()
        },

        async openReport() {
            if (!this.selectedTask) return
            this.currentView = 'report'
            await this.loadReport()
        },

        closeReport() {
            this.currentView = 'detail'
            this.reportData = {}
        },

        async loadReport() {
            if (!this.selectedTask) return
            this.reportLoading = true
            try {
                const res = await axios.get(`/api/analysis/${this.selectedTask.taskNo}/report`)
                this.reportData = res.data.data || {}
            } catch (error) {
                console.error('加载报告失败', error)
                this.showToast(error.response?.data?.message || '加载报告失败', 'error')
            } finally {
                this.reportLoading = false
                this.$nextTick(() => {
                    setTimeout(() => {
                        this.renderAllCharts()
                    }, 300)
                })
            }
        },

        async regenerateReport() {
            if (!this.selectedTask) return
            this.reportLoading = true
            try {
                const res = await axios.post(`/api/analysis/${this.selectedTask.taskNo}/regenerate`)
                this.reportData = res.data.data || {}
                this.showToast('报告已重新生成', 'success')
            } catch (error) {
                console.error('重新生成报告失败', error)
                this.showToast(error.response?.data?.message || '生成失败', 'error')
            } finally {
                this.reportLoading = false
                this.$nextTick(() => {
                    setTimeout(() => {
                        this.renderAllCharts()
                    }, 300)
                })
            }
        },

        setChartRef(id, el) {
            if (el) {
                this.chartRefs[id] = el
            }
        },

        renderAllCharts() {
            this.renderExposureRings()
        },

        renderExposureRings() {
            const metrics = this.reportData.exposureMetrics || {}
            const coverageRate = metrics.coverageRate || 0
            const firstRate = metrics.firstRate || 0
            const top3Rate = metrics.top3Rate || 0
            const top5Rate = metrics.top5Rate || 0

            this.renderRingChart('coverageRingChart', coverageRate, '#667eea', 160)
            this.renderRingChart('firstRateRingChart', firstRate, '#91CC75', 100)
            this.renderRingChart('top3RateRingChart', top3Rate, '#7B68EE', 100)
            this.renderRingChart('top5RateRingChart', top5Rate, '#FF69B4', 100)
        },

        renderRingChart(elementId, percentage, color, size) {
            const el = document.getElementById(elementId)
            if (!el) return
            if (echarts.getInstanceByDom(el)) {
                echarts.dispose(el)
            }
            const chart = echarts.init(el)
            chart.setOption({
                series: [{
                    type: 'pie',
                    radius: size > 120 ? ['65%', '85%'] : ['60%', '82%'],
                    center: ['50%', '50%'],
                    startAngle: 90,
                    silent: true,
                    label: {
                        show: true,
                        position: 'center',
                        formatter: () => percentage.toFixed(1) + '%',
                        fontSize: size > 120 ? 20 : 14,
                        fontWeight: 'bold',
                        color: '#1a1a2e',
                        lineHeight: 18
                    },
                    data: [
                        { value: Math.max(0.1, percentage), itemStyle: { color: color } },
                        { value: Math.max(0, 100 - percentage), itemStyle: { color: '#f0f0f0' } }
                    ]
                }]
            })
        },

        renderChart(chartConfig) {
            const el = this.chartRefs[chartConfig.id]
            if (!el) return
            const chart = echarts.init(el)
            const seriesData = chartConfig.series.map(s => ({
                name: s.name,
                type: chartConfig.type === 'BAR' ? 'bar' : 'line',
                data: s.data,
                smooth: true,
                itemStyle: { color: s.color },
                areaStyle: chartConfig.type === 'LINE' ? { opacity: 0.1 } : null,
                barMaxWidth: 30
            }))
            chart.setOption({
                tooltip: { trigger: 'axis' },
                legend: {
                    show: true,
                    bottom: 0,
                    textStyle: { fontSize: 11 },
                    data: seriesData.map(s => s.name)
                },
                grid: { left: '3%', right: '4%', bottom: '15%', containLabel: true },
                xAxis: {
                    type: 'category',
                    data: chartConfig.xAxis,
                    axisLabel: { fontSize: 11 }
                },
                yAxis: {
                    type: 'value',
                    axisLabel: { fontSize: 11 }
                },
                series: seriesData
            })
        },

        formatReportDate(dateStr) {
            if (!dateStr) return '--'
            const d = new Date(dateStr)
            if (isNaN(d.getTime())) return dateStr
            const pad = n => String(n).padStart(2, '0')
            return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
        },

        getTrendClass(direction) {
            if (direction === 'UP') return 'trend-up'
            if (direction === 'DOWN') return 'trend-down'
            return 'trend-flat'
        },

        getRankingBadgeClass(rank) {
            if (rank === 1) return 'top1'
            if (rank === 2) return 'top2'
            if (rank === 3) return 'top3'
            return 'normal'
        },

        parseRate(val) {
            if (!val) return 0
            const num = parseFloat(String(val).replace('%', ''))
            return isNaN(num) ? 0 : Math.min(100, Math.max(0, num))
        }
    }
}).mount('#app')