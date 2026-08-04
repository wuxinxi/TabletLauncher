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
                        <div class="item-name">${file.name}</div>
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
                    statusEl.innerText = '✅ 上传成功并已同步至媒体图库';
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
        
        function getThumbHtml(name, url) {
            const lower = name.toLowerCase();
            const isImage = lower.endsWith('.jpg') || lower.endsWith('.jpeg') || lower.endsWith('.png') || lower.endsWith('.gif');
            const isVideo = lower.endsWith('.mp4') || lower.endsWith('.mkv') || lower.endsWith('.avi');
            
            if (isImage) {
                return `<img src="${url}" loading="lazy" />`;
            } else if (isVideo) {
                return `<video src="${url}" preload="metadata"></video><div class="file-icon" style="position:absolute;z-index:1;">▶</div>`;
            } else {
                return `<div class="file-icon">📄</div>`;
            }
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
                fileList.innerHTML = '<div class="empty-state">设备图库中暂无本地文件</div>';
                return;
            }
            
            let html = '';
            currentFiles.forEach(file => {
                const sizeMb = (file.size / (1024 * 1024)).toFixed(1);
                // Safe encoding for IDs and parameters
                const encodedName = encodeURIComponent(file.name);
                const escapedName = file.name.replace(/'/g, "\\'").replace(/"/g, "&quot;");
                
                html += `
                    <div class="gallery-card" id="card-${encodedName}">
                        <div class="gallery-thumb">
                            ${getThumbHtml(file.name, file.url)}
                            <div class="gallery-overlay">
                                <a href="${file.url}" target="_blank" class="btn-preview">完整预览</a>
                            </div>
                        </div>
                        <div class="gallery-info">
                            <div class="gallery-name" title="${file.name}">${file.name}</div>
                            <div class="gallery-meta">
                                <span>${sizeMb} MB</span>
                                <button class="btn-delete-icon" onclick="openDeleteModal('${encodedName}', '${escapedName}')" title="删除">🗑️</button>
                            </div>
                        </div>
                    </div>
                `;
            });
            fileList.innerHTML = html;
        }
        
        // Custom Delete Modal Logic
        const modal = document.getElementById('confirmModal');
        const modalFileName = document.getElementById('modalFileName');
        const btnConfirmDelete = document.getElementById('btnConfirmDelete');
        
        let pendingDeleteName = null;
        let pendingDeleteEncoded = null;
        
        window.openDeleteModal = function(encodedName, name) {
            pendingDeleteEncoded = encodedName;
            pendingDeleteName = name;
            modalFileName.innerText = name;
            modal.classList.add('show');
        };
        
        window.closeModal = function() {
            modal.classList.remove('show');
            pendingDeleteEncoded = null;
            pendingDeleteName = null;
        };
        
        btnConfirmDelete.onclick = function() {
            if (!pendingDeleteEncoded) return;
            const targetId = 'card-' + pendingDeleteEncoded;
            const targetEncoded = pendingDeleteEncoded;
            
            // Close modal immediately for snappy UI
            closeModal();
            
            fetch('/api/delete?name=' + targetEncoded, { method: 'POST' })
                .then(res => {
                    if (res.ok) {
                        // Remove from DOM safely
                        const el = document.getElementById(targetId);
                        if (el) el.remove();
                        
                        // Update currentFiles array
                        currentFiles = currentFiles.filter(f => encodeURIComponent(f.name) !== targetEncoded);
                        
                        // Check if empty
                        if (currentFiles.length === 0) {
                            fileList.innerHTML = '<div class="empty-state">设备图库中暂无本地文件</div>';
                        }
                    } else {
                        alert('文件删除失败或已被移除');
                    }
                })
                .catch(e => alert('网络错误，删除请求失败'));
        };
