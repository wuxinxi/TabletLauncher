        // Tab switching
        const tabUploadBtn = document.getElementById('tabUploadBtn');
        const tabManageBtn = document.getElementById('tabManageBtn');
        const tabUpload = document.getElementById('tabUpload');
        const tabManage = document.getElementById('tabManage');
        
        tabUploadBtn.onclick = () => {
            tabUploadBtn.classList.add('active');
            tabManageBtn.classList.remove('active');
            tabUpload.classList.add('active');
            tabManage.classList.remove('active');
        };
        
        tabManageBtn.onclick = () => {
            tabManageBtn.classList.add('active');
            tabUploadBtn.classList.remove('active');
            tabManage.classList.add('active');
            tabUpload.classList.remove('active');
            loadFiles();
        };

        // 文件名来自用户，拼接到 HTML 前必须转义
        function escapeHtml(text) {
            const map = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
            return String(text).replace(/[&<>"']/g, c => map[c]);
        }

        // Upload Logic
        const dropzone = document.getElementById('dropzone');
        const fileInput = document.getElementById('fileInput');
        const uploadList = document.getElementById('uploadList');

        dropzone.addEventListener('click', () => fileInput.click());
        fileInput.addEventListener('change', (e) => {
            handleFiles(e.target.files);
            fileInput.value = ''; 
        });

        dropzone.addEventListener('dragover', (e) => {
            e.preventDefault();
            dropzone.classList.add('dragover');
        });
        dropzone.addEventListener('dragleave', () => {
            dropzone.classList.remove('dragover');
        });
        dropzone.addEventListener('drop', (e) => {
            e.preventDefault();
            dropzone.classList.remove('dragover');
            if (e.dataTransfer.files && e.dataTransfer.files.length > 0) {
                handleFiles(e.dataTransfer.files);
            }
        });

        function handleFiles(files) {
            Array.from(files).forEach(uploadFile);
        }

        function uploadFile(file) {
            const id = 'upload-' + Math.random().toString(36).substr(2, 9);
            const itemHtml = `
                <div class="item" id="${id}">
                    <div class="item-info">
                        <div class="item-name">${escapeHtml(file.name)}</div>
                        <div class="item-status" id="status-${id}">准备上传...</div>
                        <div class="progress-bar">
                            <div class="progress-fill" id="progress-${id}"></div>
                        </div>
                    </div>
                </div>
            `;
            uploadList.insertAdjacentHTML('afterbegin', itemHtml);

            const statusEl = document.getElementById(`status-${id}`);
            const progressEl = document.getElementById(`progress-${id}`);

            const xhr = new XMLHttpRequest();
            xhr.open('POST', '/api/upload?name=' + encodeURIComponent(file.name), true);

            xhr.upload.onprogress = (e) => {
                if (e.lengthComputable) {
                    const percent = Math.round((e.loaded / e.total) * 100);
                    progressEl.style.width = percent + '%';
                    statusEl.innerText = `上传中: ${percent}%`;
                }
            };

            xhr.onload = () => {
                if (xhr.status === 200) {
                    statusEl.innerText = '✅ 上传成功，可在文件管理中查看';
                    statusEl.classList.add('success');
                    progressEl.style.width = '100%';
                    progressEl.style.background = '#00e676';
                } else {
                    let errMsg = '上传失败';
                    try { errMsg = JSON.parse(xhr.responseText).message || errMsg; } catch(e) {}
                    statusEl.innerText = '❌ ' + errMsg;
                    statusEl.classList.add('error');
                    progressEl.style.background = '#ff5252';
                }
            };

            xhr.onerror = () => {
                statusEl.innerText = '❌ 网络错误，上传失败';
                statusEl.classList.add('error');
                progressEl.style.background = '#ff5252';
            };

            const formData = new FormData();
            formData.append('file', file);
            xhr.send(formData);
        }
        
        // Manage & Gallery Logic
        const fileList = document.getElementById('fileList');
        let currentFiles = [];
        
        const typeIcons = { video: '🎬', image: '🖼️', audio: '🎵', document: '📄', other: '📦' };

        function getThumbHtml(file) {
            const url = escapeHtml(file.url);
            if (file.type === 'image') {
                return `<img src="${url}" loading="lazy" />`;
            }
            if (file.type === 'video') {
                return `<video src="${url}" preload="metadata"></video><div class="file-icon" style="position:absolute;z-index:1;">▶</div>`;
            }
            return `<div class="file-icon">${typeIcons[file.type] || typeIcons.other}</div>`;
        }

        function formatSize(bytes) {
            if (bytes < 1024) return `${bytes} B`;
            if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
            return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
        }
        
        function loadFiles() {
            fileList.innerHTML = '<div class="empty-state">加载中...</div>';
            fetch('/api/files')
                .then(res => res.json())
                .then(data => {
                    currentFiles = data;
                    renderGallery();
                })
                .catch(e => {
                    fileList.innerHTML = '<div class="empty-state">加载失败，请检查网络或刷新页面</div>';
                });
        }
        
        function renderGallery() {
            if (currentFiles.length === 0) {
                fileList.innerHTML = '<div class="empty-state">设备中暂无已上传的文件</div>';
                return;
            }
            
            fileList.innerHTML = currentFiles.map((file, index) => {
                const name = escapeHtml(file.name);
                const url = escapeHtml(file.url);
                const previewBtn = file.previewable
                    ? `<a href="${url}" target="_blank" class="btn-preview">完整预览</a>`
                    : '';
                return `
                    <div class="gallery-card">
                        <div class="gallery-thumb">
                            ${getThumbHtml(file)}
                            <div class="gallery-overlay">
                                ${previewBtn}
                                <a href="${url}" download="${name}" class="btn-preview">下载</a>
                            </div>
                        </div>
                        <div class="gallery-info">
                            <div class="gallery-name" title="${name}">${name}</div>
                            <div class="gallery-meta">
                                <span>${formatSize(file.size)}</span>
                                <button class="btn-delete-icon" data-index="${index}" title="删除">🗑️</button>
                            </div>
                        </div>
                    </div>
                `;
            }).join('');
        }

        fileList.addEventListener('click', (e) => {
            const button = e.target.closest('.btn-delete-icon');
            if (button) openDeleteModal(currentFiles[Number(button.dataset.index)]);
        });
        
        // Custom Delete Modal Logic
        const modal = document.getElementById('confirmModal');
        const modalFileName = document.getElementById('modalFileName');
        const btnConfirmDelete = document.getElementById('btnConfirmDelete');
        
        let pendingDelete = null;
        
        function openDeleteModal(file) {
            pendingDelete = file;
            modalFileName.innerText = file.name;
            modal.classList.add('show');
        }
        
        window.closeModal = function() {
            modal.classList.remove('show');
            pendingDelete = null;
        };
        
        btnConfirmDelete.onclick = function() {
            if (!pendingDelete) return;
            const target = pendingDelete;
            
            // Close modal immediately for snappy UI
            closeModal();
            
            const query = `dir=${encodeURIComponent(target.dir)}&name=${encodeURIComponent(target.name)}`;
            fetch('/api/delete?' + query, { method: 'POST' })
                .then(res => {
                    if (res.ok) {
                        currentFiles = currentFiles.filter(f => f.dir !== target.dir || f.name !== target.name);
                        renderGallery();
                    } else {
                        alert('文件删除失败或已被移除');
                    }
                })
                .catch(e => alert('网络错误，删除请求失败'));
        };
