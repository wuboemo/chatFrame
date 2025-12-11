<template>
  <div class="preview">
    <div class="content-and-translation" style="height: 100%; width: 100%">
      <!-- 左侧文件预览 -->
      <div class="file-preview-container split-mode2">
        <!-- 文件预览头部，文件类型和全屏按钮 -->
        <div class="file-preview-header" style="display: flex; justify-content: space-between; align-items: center;">
          <div style="display: flex; align-items: center; height: 30px; line-height: 30px; font-size: 14px; font-weight: 700;">
            <span
              :style="{
                color: '#66b1ff',
                cursor: 'default',
                marginRight: '15px'
              }"
            >
              资料预览
            </span>
            <!-- 页数显示和翻页控制 -->
            <div v-if="totalPages" style="display: flex; align-items: center; margin-left: 20px; border: 1px solid #ddd; border-radius: 4px; padding: 2px 8px;">
              <Tooltip content="上一页" placement="bottom">
                <Icon
                  @click="goToPreviousPage"
                  :type="currentDisplayPage > 1 ? 'md-arrow-back' : 'md-arrow-back'"
                  :size="18"
                  :style="{
                    color: currentDisplayPage > 1 ? '#333' : '#ccc',
                    cursor: currentDisplayPage > 1 ? 'pointer' : 'not-allowed',
                    marginRight: '8px'
                  }"
                ></Icon>
              </Tooltip>
              <span style="font-size: 12px; color: #666; margin: 0 8px;">
                {{ currentDisplayPage }} / {{ totalPages }}
              </span>
              <Tooltip content="下一页" placement="bottom">
                <Icon
                  @click="goToNextPage"
                  :type="currentDisplayPage < totalPages ? 'md-arrow-forward' : 'md-arrow-forward'"
                  :size="18"
                  :style="{
                    color: currentDisplayPage < totalPages ? '#333' : '#ccc',
                    cursor: currentDisplayPage < totalPages ? 'pointer' : 'not-allowed',
                    marginLeft: '8px'
                  }"
                ></Icon>
              </Tooltip>
            </div>
          </div>
          <div class="full-screen-btn-con">
            <!-- PDF.js 缩放控制 -->
            <Tooltip content="重置缩放" placement="bottom">
              <img @click="resetZoom" src="@/assets/fd-forum/img/icon/重置缩放.png" class="pdf-icon">
            </Tooltip>

            <Tooltip content="适应宽度" placement="bottom">
              <img @click="fitToWidth" src="@/assets/fd-forum/img/icon/自适应宽度.png" class="pdf-icon">
            </Tooltip>

            <Tooltip content="适应高度" placement="bottom">
              <img @click="fitToPage" src="@/assets/fd-forum/img/icon/自适应高度.png" class="pdf-icon">
            </Tooltip>
            <Tooltip content="缩小" placement="bottom">
              <img @click="zoomOut" src="@/assets/fd-forum/img/icon/缩小.png" class="pdf-icon">
            </Tooltip>
            <span style="margin: 0 8px; font-size: 14px;">{{ Math.round(getTotalScale() * 100) }}%</span>
            <Tooltip content="放大" placement="bottom">
              <img @click="zoomIn" src="@/assets/fd-forum/img/icon/放大.png" class="pdf-icon">
            </Tooltip>

            <Tooltip content="左旋转90度" placement="bottom">
              <img @click="rotateLeft" src="@/assets/fd-forum/img/icon/左旋转.png" class="pdf-icon">
            </Tooltip>
            <Tooltip content="右旋转90度" placement="bottom">
              <img @click="rotateRight" src="@/assets/fd-forum/img/icon/右旋转.png" class="pdf-icon">
            </Tooltip>
            <!-- 删除了两个翻译按钮 -->
            <Tooltip content="全屏" placement="bottom">
              <img @click="toggleFullScreen" src="@/assets/fd-forum/img/icon/全屏.png" class="pdf-icon">
            </Tooltip>
            <Tooltip :content="fileVisible ? '隐藏文件' : '显示文件'" placement="bottom">
              <img
                @click="fileVisible = !fileVisible"
                :src="currentIcon"
                class="pdf-icon"
              />
            </Tooltip>
          </div>
        </div>
        <!-- 文件内容区域，受 fileVisible 控制 -->
        <div class="pdfArea" :class="{ 'hidden': !fileVisible }"
             :style="{ height: `450px)` }">
          <!-- 显示错误信息 -->
          <div v-if="previewError">
            <p style="color: red; font-size: 14px; margin-top: 30px;">{{ previewError }}</p>
          </div>
          <div v-else ref="scrollContainer" class="pdf-scroll-container" @scroll="handleScroll">
            <div v-show="isFullscreen" ref="pdfContainer" class="pdfArea">
              <iframe :src="src + '#toolbar=0'" width="100%" :style="{ height: `calc(100% - 5px)` }"></iframe>
            </div>
            <div v-show="!isFullscreen" style="height: 100%">
              <!-- 优化的PDF.js 渲染容器 -->
              <div ref="pdfViewer" class="pdf-viewer">
                <!-- 虚拟滚动容器 -->
                <div class="virtual-scroll-container" :style="{ height: `${totalContentHeight}px` }">
                  <div
                    v-for="pageNum in visiblePages"
                    :key="pageNum"
                    :ref="`page-${pageNum}`"
                    class="pdf-page-container"
                    :data-page-number="pageNum"
                    :style="{
                      position: 'relative',
                      marginTop: pageNum > 1 ? '0px' : `${getPageTop(pageNum)}px`,
                      width: 'fit-content'
                    }"
                  >
                    <canvas :ref="`canvas-${pageNum}`"></canvas>
                  </div>
                </div>
              </div>
              <div v-if="loading" class="loading"> <i class="el-icon-loading"></i> 加载中...</div>
            </div>
          </div>
        </div>
        <!-- 文件隐藏提示 -->
        <div class="file-hidden-message" :class="{ 'hidden': fileVisible }">
          <p style="margin-top: 30px">文件隐藏中</p>
        </div>
      </div>
    </div>
  </div>
</template>

<script>
import axios from "axios";
import { debounce } from 'lodash';
import { ref, computed } from 'vue'
// 导入PDF.js
import * as pdfjsLib from 'pdfjs-dist';
import 'pdfjs-dist/web/pdf_viewer.css';
import showIcon from '@/assets/fd-forum/img/icon/显示文件.png'
import hideIcon from '@/assets/fd-forum/img/icon/隐藏文件.png'

// 设置PDF.js worker
pdfjsLib.GlobalWorkerOptions.workerSrc = new URL('@/assets/js/pdf.worker.js', import.meta.url).toString();

const fileVisible = ref(false)
const currentIcon = computed(() => fileVisible.value ? showIcon : hideIcon)

let pdfWindow = null;
export default {
  name: "preview",
  props: {
    file: Object,
    read: Boolean,
    dynamicHeight: {
      type: Number,
      default: 0
    }
  },
  watch: {
    file: {
      immediate: true,
      handler(newFile) {
        if (newFile.id) {
          if (newFile.folder === 1) {
            this.preview = 'folder'
            this.previewError = '请选择文件夹中的具体文件';
          } else {
            this.preview = 'file'
            this.previewError = ''
            this.goPreview(newFile.id);
          }
        }
      }
    }
  },
  data() {
    return {
      isFullscreen: false,
      loading: false,
      numPages: 0,
      src: null,
      previewError: "",
      preview:'file',
      fileVisible: true,
      fileId: '',
      totalPages: '',
      currentDisplayPage: 1,
      isScrolling: false,
      isJumpingToPage: false,
      // PDF.js 相关
      pdfDoc: null,
      scale: 1,
      oldScale: 1,
      minScale: 0.5,
      maxScale: 3,
      zoomStep: 0.1,
      baseScale: 1,
      rotation: 0,
      // 虚拟滚动相关
      pageHeights: [],
      pageWidths: [],
      totalContentHeight: 0,
      totalContentWidth: 0,
      visiblePages: [],
      renderBuffer: 15,
      renderedPages: new Set(),
      lastVisiblePages: [],
      cleanupThreshold: 30,
      // 滚动位置跟踪
      lastScrollTop: 0,
      lastScrollLeft: 0,
      isScrollingToTop: false,
      initialRenderComplete: false,
      isZooming: false,
      preservedPageNumber: 1,
    }
  },
  computed: {
    user() {
      return this.$store.state.user;
    },
  },
  mounted() {
    document.addEventListener('fullscreenchange', this.handleFullScreenChange);
    document.addEventListener('webkitfullscreenchange', this.handleFullScreenChange);
    document.addEventListener('mozfullscreenchange', this.handleFullScreenChange);
    document.addEventListener('MSFullscreenChange', this.handleFullScreenChange);
    this.addHorizontalScroll();
  },
  beforeDestroy() {
    document.removeEventListener('fullscreenchange', this.handleFullScreenChange);
    document.removeEventListener('webkitfullscreenchange', this.handleFullScreenChange);
    document.removeEventListener('mozfullscreenchange', this.handleFullScreenChange);
    document.removeEventListener('MSFullscreenChange', this.handleFullScreenChange);
  },
  methods: {
    getTotalScale() {
      return this.baseScale * this.scale;
    },
    async loadPDF(pdfUrl) {
      this.loading = true;
      try {
        const loadingTask = pdfjsLib.getDocument(pdfUrl);
        this.pdfDoc = await loadingTask.promise;
        this.totalPages = this.pdfDoc.numPages;
        this.pageHeights = new Array(this.totalPages).fill(0);
        this.pageWidths = new Array(this.totalPages).fill(0);
        this.totalContentHeight = this.totalPages * 800;
        this.renderedPages.clear();
        this.lastVisiblePages = [];
        this.currentDisplayPage = 1;
        this.lastScrollTop = 0;
        this.lastScrollLeft = 0;
        this.isScrollingToTop = false;
        this.initialRenderComplete = false;
        this.$nextTick(() => {
          if (this.$refs.scrollContainer) {
            this.$refs.scrollContainer.scrollTop = 0;
            this.$refs.scrollContainer.scrollLeft = 0;
          }
        });
        this.$nextTick(() => {
          setTimeout(() => {
            this.performInitialRender();
          }, 100);
        });
      } catch (error) {
        console.error('PDF加载失败:', error);
        this.previewError = "PDF文件加载失败，请稍后重试。";
      } finally {
        this.loading = false;
        this.$nextTick(() => {
          this.handleContainerOverflow();
        });
      }
    },
    async performInitialRender() {
      const container = this.$refs.scrollContainer;
      if (!container) {
        setTimeout(() => this.performInitialRender(), 100);
        return;
      }
      this.visiblePages = [1];
      await this.renderVisiblePages();
      await this.calculatePageDimensions();
      this.renderedPages.clear();
      await this.renderVisiblePages();
      this.initialRenderComplete = true;
      this.handleContainerOverflow();
    },
    getPageTop(pageNum) {
      let top = 0;
      for (let i = 0; i < pageNum - 1; i++) {
        top += this.pageHeights[i] + 20;
      }
      return top;
    },
    calculateVisiblePages() {
      const container = this.$refs.scrollContainer;
      if (!container) return;
      const scrollTop = container.scrollTop;
      const clientHeight = container.clientHeight;
      const isNearTop = scrollTop < 100;
      this.isScrollingToTop = isNearTop;
      const avgPageHeight = this.getAveragePageHeight();
      let startIndex, endIndex;
      if (isNearTop) {
        startIndex = 0;
        endIndex = Math.min(this.totalPages - 1, Math.ceil((scrollTop + clientHeight) / (avgPageHeight + 20)) + this.renderBuffer);
      } else {
        startIndex = Math.max(0, Math.floor(scrollTop / (avgPageHeight + 20)) - this.renderBuffer);
        endIndex = Math.min(this.totalPages - 1, Math.ceil((scrollTop + clientHeight) / (avgPageHeight + 20)) + this.renderBuffer);
      }
      const newVisiblePages = [];
      for (let i = startIndex; i <= endIndex; i++) {
        newVisiblePages.push(i + 1);
      }
      const hasChanges = this.hasPageListChanged(this.visiblePages, newVisiblePages);
      if (hasChanges) {
        this.visiblePages = newVisiblePages;
        this.$nextTick(() => {
          this.renderVisiblePages();
        });
      }
      this.cleanupDistantPages();
    },
    getAveragePageHeight() {
      const renderedHeights = this.pageHeights.filter(height => height > 0);
      if (renderedHeights.length > 0) {
        return renderedHeights.reduce((sum, height) => sum + height, 0) / renderedHeights.length;
      }
      return 800;
    },
    hasPageListChanged(oldList, newList) {
      if (oldList.length !== newList.length) return true;
      for (let i = 0; i < oldList.length; i++) {
        if (oldList[i] !== newList[i]) return true;
      }
      return false;
    },
    cleanupDistantPages() {
      if (this.visiblePages.length === 0) return;
      const minVisiblePage = Math.min(...this.visiblePages);
      const maxVisiblePage = Math.max(...this.visiblePages);
      const pagesToRemove = [];
      this.renderedPages.forEach(pageNum => {
        if (pageNum < minVisiblePage - this.cleanupThreshold ||
          pageNum > maxVisiblePage + this.cleanupThreshold) {
          pagesToRemove.push(pageNum);
        }
      });
      pagesToRemove.forEach(pageNum => {
        this.renderedPages.delete(pageNum);
      });
    },
    async renderVisiblePages() {
      if (!this.initialRenderComplete && this.visiblePages.length === 0 && this.totalPages > 0) {
        this.visiblePages = [1];
      }
      if (this.visiblePages.length === 0) return;
      const pagesToRender = this.visiblePages.filter(page => !this.renderedPages.has(page));
      if (pagesToRender.length > 0) {
        await this.renderPages(pagesToRender);
      }
    },
    async renderPages(pageNums) {
      for (const pageNum of pageNums) {
        if (this.renderedPages.has(pageNum)) continue;
        try {
          await this.renderPage(pageNum);
          this.renderedPages.add(pageNum);
        } catch (error) {
          console.error(`渲染第${pageNum}页失败:`, error);
        }
      }
    },
    async renderPage(pageNum) {
      if (!this.pdfDoc) return;
      try {
        const page = await this.pdfDoc.getPage(pageNum);
        const viewport = page.getViewport({
          scale: this.getTotalScale(),
          rotation: this.rotation
        });
        const canvasRefs = this.$refs[`canvas-${pageNum}`];
        if (!canvasRefs || canvasRefs.length === 0) {
          console.warn(`页面 ${pageNum} 的canvas元素未找到`);
          return;
        }
        const canvas = canvasRefs[0];
        const context = canvas.getContext('2d');
        canvas.width = viewport.width;
        canvas.height = viewport.height;
        this.pageHeights[pageNum - 1] = viewport.height;
        this.pageWidths[pageNum - 1] = viewport.width;
        const renderContext = {
          canvasContext: context,
          viewport: viewport
        };
        await page.render(renderContext).promise;
      } catch (error) {
        console.error(`渲染第${pageNum}页失败:`, error);
      }
    },
    calculateTotalDimensions() {
      this.totalContentHeight = this.pageHeights.reduce((sum, height) => sum + height, 0) + (this.totalPages - 1) * 20;
      const maxPageWidth = Math.max(...this.pageWidths.filter(w => w > 0));
      this.totalContentWidth = maxPageWidth;
      this.$nextTick(() => {
        const container = this.$refs.scrollContainer;
        if (container) {
          container.style.overflowX = 'auto';
          container.style.overflowY = 'auto';
        }
      });
    },
    async reRenderVisiblePages() {
      const container = this.$refs.scrollContainer;
      const preservedScrollTop = container ? container.scrollTop : 0;
      const preservedScrollLeft = container ? container.scrollLeft : 0;
      this.preservedPageNumber = this.currentDisplayPage;
      this.isZooming = true;
      try {
        this.renderedPages.clear();
        await this.renderVisiblePages();
        this.$nextTick(() => {
          if (container) {
            const ratio = this.scale / this.oldScale;
            container.scrollTo({
              top: preservedScrollTop * ratio,
              left: preservedScrollLeft,
              behavior: 'auto'
            });
          }
        });
        this.currentDisplayPage = this.preservedPageNumber;
        this.$nextTick(() => {
          this.handleContainerOverflow();
        });
      } finally {
        setTimeout(() => {
          this.isZooming = false;
        }, 300);
      }
    },
    handleContainerOverflow() {
      const container = this.$refs.scrollContainer;
      if (!container) return;
      container.style.overflowX = 'auto';
      container.style.overflowY = 'auto';
    },
    async fitToWidth() {
      if (!this.pdfDoc) return;
      const containerWidth = this.$refs.scrollContainer.clientWidth - 40;
      const page = await this.pdfDoc.getPage(1);
      const viewport = page.getViewport({ scale: 1 });
      this.baseScale = containerWidth / viewport.width;
      this.scale = 1;
      await this.calculatePageDimensions();
      await this.reRenderVisiblePages();
    },
    async fitToPage() {
      if (!this.pdfDoc) return;
      const containerHeight = this.$refs.scrollContainer.clientHeight - 40;
      const page = await this.pdfDoc.getPage(1);
      const viewport = page.getViewport({ scale: 1 });
      const scaleByWidth = (this.$refs.scrollContainer.clientWidth - 40) / viewport.width;
      const scaleByHeight = containerHeight / viewport.height;
      this.baseScale = Math.min(scaleByWidth, scaleByHeight);
      this.scale = 1;
      await this.calculatePageDimensions();
      await this.reRenderVisiblePages();
    },
    async calculatePageDimensions() {
      for (let pageNum = 1; pageNum <= this.totalPages; pageNum++) {
        try {
          const page = await this.pdfDoc.getPage(pageNum);
          const viewport = page.getViewport({ scale: this.getTotalScale() });
          if (this.rotation % 180 === 90) {
            this.pageHeights[pageNum - 1] = viewport.width;
            this.pageWidths[pageNum - 1] = viewport.height;
          } else {
            this.pageHeights[pageNum - 1] = viewport.height;
            this.pageWidths[pageNum - 1] = viewport.width;
          }
        } catch (error) {
          console.error(`计算第${pageNum}页尺寸失败:`, error);
        }
      }
      this.calculateTotalDimensions();
    },
    async zoomIn() {
      if (this.scale < this.maxScale) {
        const oldScale = this.scale;
        this.scale = Math.min(this.scale + this.zoomStep, this.maxScale);
        this.oldScale = oldScale;
        await this.reRenderVisiblePages();
      }
    },
    async zoomOut() {
      if (this.scale > this.minScale) {
        const oldScale = this.scale;
        this.scale = Math.max(this.scale - this.zoomStep, this.minScale);
        this.oldScale = oldScale;
        await this.reRenderVisiblePages();
      }
    },
    async resetZoom() {
      this.scale = 1;
      this.baseScale = 1;
      this.rotation = 0;
      await this.calculatePageDimensions();
      await this.reRenderVisiblePages();
    },
    async rotateLeft() {
      this.rotation = (this.rotation - 90 + 360) % 360;
      const container = this.$refs.scrollContainer;
      const preservedScrollTop = container ? container.scrollTop : 0;
      const preservedScrollLeft = container ? container.scrollLeft : 0;
      const preservedPageNumber = this.currentDisplayPage;
      this.isZooming = true;
      try {
        await this.calculatePageDimensions();
        this.renderedPages.clear();
        await this.renderVisiblePages();
        this.$nextTick(() => {
          if (container) {
            const ratio = this.scale / this.oldScale;
            container.scrollTo({
              top: preservedScrollTop * ratio,
              left: preservedScrollLeft,
              behavior: 'auto'
            });
          }
          this.currentDisplayPage = preservedPageNumber;
        });
        this.$nextTick(() => {
          this.handleContainerOverflow();
        });
      } finally {
        setTimeout(() => {
          this.isZooming = false;
        }, 500);
      }
    },
    async rotateRight() {
      this.rotation = (this.rotation + 90) % 360;
      const container = this.$refs.scrollContainer;
      const preservedScrollTop = container ? container.scrollTop : 0;
      const preservedScrollLeft = container ? container.scrollLeft : 0;
      const preservedPageNumber = this.currentDisplayPage;
      this.isZooming = true;
      try {
        await this.calculatePageDimensions();
        this.renderedPages.clear();
        await this.renderVisiblePages();
        this.$nextTick(() => {
          if (container) {
            const ratio = this.scale / this.oldScale;
            container.scrollTo({
              top: preservedScrollTop * ratio,
              left: preservedScrollLeft,
              behavior: 'auto'
            });
          }
          this.currentDisplayPage = preservedPageNumber;
        });
        this.$nextTick(() => {
          this.handleContainerOverflow();
        });
      } finally {
        setTimeout(() => {
          this.isZooming = false;
        }, 500);
      }
    },
    handleFullScreenChange() {
      const isFullscreen =
        document.fullscreenElement ||
        document.webkitFullscreenElement ||
        document.mozFullScreenElement ||
        document.msFullscreenChange;
      this.isFullscreen = !!isFullscreen;
    },
    goPreview2() {
      let file = this.file;
      this.preview = 'file'
      this.selectedFile = file;
      if (this.selectedFile) {
        this.$axios
          .get(this.$FdForum + `file/previewFile`,
            {
              params: {
                fileId: file.id,
              },
              responseType: 'blob'
            })
          .then((res) => {
            let { data, headers } = res;
            let reader = new FileReader();
            reader.onload = () => {
              try {
                let json = JSON.parse(reader.result);
                if (json.success === false) {
                  this.previewError = json.message || "预览失败，请稍后重试。";
                  this.$message.error(this.previewError);
                  return;
                }
              } catch (e) {
                let blob = new Blob([res.data], { type: `application/pdf;charset=utf-8` });
                this.src = URL.createObjectURL(blob);
                this.previewView = true;
                this.previewError = "";
                this.totalPages = res.headers['x-total-pages'];
                this.loadPDF(this.src);
              }
            };
            reader.readAsText(data);
          })
          .catch((err) => {
            console.error(err);
            this.previewError = "文件加载失败，请稍后重试。";
            this.$message.error(this.previewError);
          });
      }
    },
    handleScroll: debounce(function() {
      const container = this.$refs.scrollContainer;
      if (!container) return;
      if (this.isZooming) return;
      const currentScrollTop = container.scrollTop;
      const currentScrollLeft = container.scrollLeft;
      const scrollingUp = currentScrollTop < this.lastScrollTop;
      const isNearTop = currentScrollTop < 100;
      this.lastScrollTop = currentScrollTop;
      this.lastScrollLeft = currentScrollLeft;
      this.calculateVisiblePages();
      if (this.loading || this.visiblePages.length === 0) return;
      const scrollTop = container.scrollTop;
      const clientHeight = container.clientHeight;
      const viewportCenter = scrollTop + clientHeight / 2;
      let closestPage = this.currentDisplayPage;
      let minDistance = Infinity;
      this.visiblePages.forEach(pageNum => {
        const pageTop = this.getPageTop(pageNum);
        const pageHeight = this.pageHeights[pageNum - 1] || 800;
        const pageBottom = pageTop + pageHeight;
        const pageCenter = (pageTop + pageBottom) / 2;
        const distance = Math.abs(pageCenter - viewportCenter);
        if (distance < minDistance) {
          minDistance = distance;
          closestPage = pageNum;
        }
      });
      if (isNearTop && closestPage !== 1) {
        closestPage = 1;
      }
      if (this.currentDisplayPage !== closestPage && !this.isJumpingToPage && !this.isZooming) {
        this.currentDisplayPage = closestPage;
      }
    }, 100),
    toggleFullScreen() {
      const pdfUrl = this.src || '';
      const encodedUrl = encodeURIComponent(pdfUrl);
      const screenWidth = window.screen.availWidth;
      const screenHeight = window.screen.availHeight;
      const features = `width=${screenWidth},height=${screenHeight},top=0,left=0,fullscreen=yes`;
      if (pdfWindow && !pdfWindow.closed) {
        pdfWindow.postMessage({type: 'updatePdfUrl', url: pdfUrl}, '*');
        pdfWindow.focus();
      } else {
        pdfWindow = window.open(`/#/pdfPreview?url=${encodedUrl}`, '_blank', features);
        if (!pdfWindow) {
          this.$message.error('无法打开新窗口，请检查浏览器弹窗拦截设置');
        }
      }
    },
    // 预览 - 切换文件时重置到第一页
    goPreview(fileId) {
      this.currentDisplayPage = 1;
      this.fileId = fileId;
      this.lastScrollTop = 0;
      this.lastScrollLeft = 0;
      this.isScrollingToTop = false;
      this.initialRenderComplete = false;
      this.rotation = 0;
      this.$nextTick(() => {
        if (this.$refs.scrollContainer) {
          this.$refs.scrollContainer.scrollTop = 0;
          this.$refs.scrollContainer.scrollLeft = 0;
        }
      });
      this.goPreview2();
    },
    async goToPreviousPage() {
      if (this.isJumpingToPage || this.currentDisplayPage <= 1) return;
      this.isJumpingToPage = true;
      this.currentDisplayPage--;
      try {
        await this.scrollToPage(this.currentDisplayPage);
      } finally {
        this.isJumpingToPage = false;
      }
    },
    async goToNextPage() {
      if (this.isJumpingToPage || this.currentDisplayPage >= this.totalPages) return;
      this.isJumpingToPage = true;
      this.currentDisplayPage++;
      try {
        await this.scrollToPage(this.currentDisplayPage);
      } finally {
        this.isJumpingToPage = false;
      }
    },
    async scrollToPage(pageNum) {
      const container = this.$refs.scrollContainer;
      if (!container) return;
      const targetScrollTop = this.getPageTop(pageNum) - 20;
      container.scrollTo({
        top: targetScrollTop,
        behavior: 'smooth'
      });
      setTimeout(() => {
        this.calculateVisiblePages();
      }, 300);
    },
    hasHorizontalScrollbar() {
      const container = this.$refs.scrollContainer;
      if (!container) return false;
      return container.scrollWidth > container.clientWidth;
    },
    addHorizontalScroll() {
      this.$nextTick(() => {
        const container = this.$refs.scrollContainer;
        if (!container) return;
        container.addEventListener('wheel', (event) => {
          const hasHorizontalScroll = this.hasHorizontalScrollbar();
          if (hasHorizontalScroll) {
            return;
          } else {
            if (this.getTotalScale() > 1) {
              event.preventDefault();
              const scrollAmount = event.deltaY > 0 ? 50 : -50;
              container.scrollLeft += scrollAmount;
              this.lastScrollLeft = container.scrollLeft;
            }
          }
        }, { passive: false });
        container.addEventListener('keydown', (event) => {
          if (this.hasHorizontalScrollbar() || this.getTotalScale() > 1) {
            if (event.key === 'ArrowLeft') {
              event.preventDefault();
              container.scrollLeft -= 50;
              this.lastScrollLeft = container.scrollLeft;
            } else if (event.key === 'ArrowRight') {
              event.preventDefault();
              container.scrollLeft += 50;
              this.lastScrollLeft = container.scrollLeft;
            }
          }
        });
        container.tabIndex = 0;
      });
    },
  },
}
</script>

<style scoped>
/* 主容器布局 */
.content-and-translation {
  display: flex;
  flex: 1;
  height: 100%;
  transition: all 0.3s ease;
}
.content-and-translation.with-translation {
  /* 翻译模式：左右分屏布局 */
}
/* 文件预览容器 */
.file-preview-container {
  display: flex;
  flex: 1;
  height: 100%;
  flex-direction: column;
  transition: all 0.3s ease;
}
/* 分屏模式下的文件预览 */
.file-preview-container.split-mode {
  width: 50%;
  max-width: 50%;
  border-right: 1px solid #e8e8e8;
}
.file-preview-container.split-mode2 {
  width: 100%;
  max-width: 100%;
  border-right: 1px solid #e8e8e8;
}
/* 页数显示和翻页按钮样式 */
.page-navigation {
  display: flex;
  align-items: center;
  margin-left: 20px;
  border: 1px solid #ddd;
  border-radius: 4px;
  padding: 2px 8px;
  background-color: #f9f9f9;
}
.page-navigation .ivu-icon {
  transition: color 0.3s ease;
}
.page-navigation .ivu-icon:hover {
  color: #1890ff !important;
}
.page-info {
  font-size: 12px;
  color: #666;
  margin: 0 8px;
  font-weight: 500;
}
/* 优化的翻译侧边栏 */
.translation-sidebar-enhanced {
  width: 50%;
  max-width: 50%;
  height: 100%;
  background: #ffffff;
  border-left: 1px solid #e8e8e8;
  display: flex;
  flex-direction: column;
  box-shadow: -2px 0 8px rgba(0, 0, 0, 0.1);
}
/* 翻译头部 */
.translation-header-enhanced {
  padding: 16px 20px;
  border-bottom: 1px solid #e8e8e8;
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: #fafafa;
  min-height: 60px;
}
.header-title {
  display: flex;
  align-items: center;
  font-size: 16px;
  font-weight: 600;
  color: #262626;
}
.header-actions {
  display: flex;
  align-items: center;
}
.header-actions .ivu-icon {
  transition: all 0.3s ease;
}
.header-actions .ivu-icon:hover {
  color: #1890ff;
  transform: scale(1.1);
}
/* 翻译进度指示器 */
.translation-progress {
  padding: 12px 20px;
  background: #f6ffed;
  border-bottom: 1px solid #b7eb8f;
}
.progress-item {
  display: flex;
  align-items: center;
  margin-bottom: 8px;
  color: #52c41a;
  font-size: 14px;
}
.progress-item:last-child {
  margin-bottom: 0;
}
.loading-icon {
  animation: rotate 1.5s linear infinite;
  margin-right: 8px;
}
@keyframes rotate {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}
/* 翻译内容区域 */
.translation-content-enhanced {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
  background: #ffffff;
}
/* 翻译统计 */
.translation-stats {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 16px;
  background: #f0f2f5;
  border-radius: 6px;
  margin-bottom: 20px;
  font-size: 14px;
}
.stat-item {
  display: flex;
  align-items: center;
}
.stat-label {
  color: #666;
  margin-right: 8px;
}
.stat-value {
  font-weight: 600;
  color: #1890ff;
  background: #e6f7ff;
  padding: 2px 8px;
  border-radius: 4px;
}
/* 页面翻译结果 */
.page-result-enhanced {
  margin-bottom: 24px;
  background: #ffffff;
  border: 1px solid #e8e8e8;
  border-radius: 8px;
  overflow: hidden;
  transition: all 0.3s ease;
}
.page-result-enhanced:hover {
  border-color: #1890ff;
  box-shadow: 0 2px 8px rgba(24, 144, 255, 0.1);
}
.page-header {
  padding: 12px 16px;
  background: #fafafa;
  border-bottom: 1px solid #e8e8e8;
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.page-number {
  display: flex;
  align-items: center;
  font-weight: 500;
  color: #262626;
  font-size: 14px;
}
.page-actions {
  display: flex;
  align-items: center;
}
.page-actions .ivu-icon {
  transition: all 0.3s ease;
}
.page-actions .ivu-icon:hover {
  color: #1890ff;
  transform: scale(1.1);
}
.translated-text-enhanced {
  padding: 16px;
  line-height: 1.6;
  font-size: 14px;
  color: #262626;
  text-align: left;
  word-break: break-word;
}
.page-divider {
  margin: 0;
  border-color: #e8e8e8;
}
/* 空状态 */
.empty-state {
  text-align: center;
  padding: 60px 20px;
  color: #999;
}
.empty-text {
  font-size: 16px;
  color: #595959;
  margin-bottom: 8px;
  font-weight: 500;
}
.empty-hint {
  font-size: 14px;
  color: #8c8c8c;
}
/* 翻译底部 */
.translation-footer-enhanced {
  padding: 16px 20px;
  border-top: 1px solid #e8e8e8;
  background: #fafafa;
}
.disclaimer {
  display: flex;
  align-items: center;
  font-size: 12px;
  color: #8c8c8c;
  text-align: center;
  justify-content: center;
  line-height: 1.4;
}
/* 原有样式保留 */
.file-content {
  flex: 1;
  position: relative;
}
.pdf-scroll-container {
  height: 100%;
  overflow-y: auto;
  position: relative;
  outline: none; /* 移除焦点边框 */
}
.pdf-viewer {
  width: fit-content; /* 改为适应内容宽度 */
  min-width: 100%;
  padding: 20px;
  background-color: #f5f5f5;
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center; /* 居中显示 */
}
.virtual-scroll-container {
  position: relative;
  width: fit-content; /* 适应内容宽度 */
  min-width: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
}
.pdf-page-container {
  background: white;
  box-shadow: 0 2px 8px rgba(0,0,0,0.1);
  margin: 0 auto 20px auto;
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 10px;
  width: fit-content;
  max-width: 100%;
}
.pdf-page-container canvas {
  height: auto;
  display: block;
  max-width: none;
}
.loading {
  text-align: center;
  padding: 20px;
  color: #666;
}
.pdfArea {
  width: 100%;
  height: calc(100% - 30px);
  overflow: auto;
  border: 1px solid #ccc;
  background: #f8f8f8;
}
/* 响应式设计 */
@media (max-width: 768px) {
  .content-and-translation.with-translation {
    flex-direction: column;
  }
  .file-preview-container.split-mode {
    width: 100%;
    max-width: 100%;
    border-right: none;
    border-bottom: 1px solid #e8e8e8;
  }
  .translation-sidebar-enhanced {
    width: 100%;
    max-width: 100%;
  }
  .translation-stats {
    flex-direction: column;
    gap: 8px;
    align-items: stretch;
  }
}
.pdf-icon {
  width: 23px;
  height: 23px;
  cursor: pointer;
  vertical-align: middle;
}
.pdf-icon:hover {
  opacity: 0.7;
}
/* 在现有的<style>部分添加这些样式 */

/* 文件隐藏状态 */
.hidden {
  display: none !important;
}

/* 隐藏提示样式 */
.file-hidden-message {
  display: flex;
  justify-content: center;
  align-items: center;
  height: 100%;
  background: #f8f8f8;
  border: 1px solid #ccc;
  margin-top: 10px;
}

.file-hidden-message.hidden {
  display: none !important;
}

/* 可选：如果希望隐藏时保持空间占位，使用visibility */
/*
.hidden {
  visibility: hidden;
}
.file-hidden-message.hidden {
  visibility: hidden;
}
*/

/* 可选：如果希望隐藏时淡出效果，使用opacity */
/*
.fade-out {
  opacity: 0;
  transition: opacity 0.3s ease;
}

.fade-in {
  opacity: 1;
  transition: opacity 0.3s ease;
}
*/
</style>
