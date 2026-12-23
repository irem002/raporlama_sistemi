document.addEventListener("DOMContentLoaded", () => {
    const API_BASE = "/api";

    const token = localStorage.getItem("token");
    const role = localStorage.getItem("role");
    const path = window.location.pathname;
    const page = path.substring(path.lastIndexOf('/') + 1);

    let isReportLocked = false;
    let currentWeekNum = null;
    let currentYearNum = null;
    let currentReportId = null;
    let loadedTasksList = []; // Canlı tabloda yüklü olan maddeler listesi
    let isEditingRejectedReport = false; // Reddedilen raporu mu düzenliyoruz?

    // URL Parametrelerini Kontrol Et
    const urlParams = new URLSearchParams(window.location.search);
    const editReportId = urlParams.get('editReportId');

    // 1. JWT Token helper
    function getHeaders() {
        const headers = {
            "Content-Type": "application/json"
        };
        if (token) {
            headers["Authorization"] = `Bearer ${token}`;
        }
        return headers;
    }

    // 2. Rol Tabanlı Yetkilendirme & Yönlendirme Kontrolü
    if (page !== "login.html" && page !== "login") {
        if (!token) {
            window.location.href = "login.html";
            return;
        }

        if (role === "CHIEF") {
            if (!page || page === "index.html" || page === "engineer-archive.html") {
                window.location.href = "chief.html";
                return;
            }
        } else if (role === "ENGINEER") {
            if (page === "chief.html" || page === "chief-archive.html") {
                window.location.href = "index.html";
                return;
            }
        }
    }

    // 3. Kullanıcı Bilgilerini Doldur (index, engineer-archive, chief, chief-archive)
    const userInfoName = document.getElementById("userInfoName");
    const userInfoSicil = document.getElementById("userInfoSicil");
    const fullName = localStorage.getItem("fullName");
    const username = localStorage.getItem("username");

    if (userInfoName && fullName) userInfoName.textContent = fullName;
    if (userInfoSicil && username) userInfoSicil.textContent = `Sicil No: ${username}`;

    // 3.1. Dinamik Dönem & Deadline Bilgilerini Yükleme
    const currentWeekTitle = document.getElementById("currentWeekTitle");
    const currentWeekRange = document.getElementById("currentWeekRange");
    const remainingTimeText = document.getElementById("remainingTimeText");
    const deadlineDateTimeText = document.getElementById("deadlineDateTimeText");

    function loadCurrentPeriod() {
        fetch(`${API_BASE}/settings/current-period`, {
            method: "GET",
            headers: getHeaders()
        })
        .then(res => {
            if (res.status === 401 || res.status === 403) {
                localStorage.removeItem("token");
                localStorage.removeItem("role");
                window.location.href = "login.html";
                return;
            }
            if (!res.ok) throw new Error("Dönem bilgileri alınamadı!");
            return res.json();
        })
        .then(data => {
            if (!data) return;
            // Eğer reddedilen bir rapor düzenlenmiyorsa üst dönemi doldur
            if (!isEditingRejectedReport) {
                currentWeekNum = data.weekNumber;
                currentYearNum = data.year;

                if (currentWeekTitle) currentWeekTitle.textContent = `${data.weekNumber}. Hafta`;
                if (currentWeekRange) {
                    currentWeekRange.textContent = `${formatTurkishDate(data.startDate)} - ${formatTurkishDate(data.endDate)}`;
                }
            }
            
            if (remainingTimeText) remainingTimeText.textContent = data.formattedRemainingTime;
            if (deadlineDateTimeText && data.deadlineDateTime) {
                const datePart = data.deadlineDateTime.includes(" ") 
                    ? data.deadlineDateTime.split(" ")[0] 
                    : data.deadlineDateTime.split("T")[0];
                deadlineDateTimeText.textContent = `Son Teslim: ${formatTurkishDate(datePart)} ${data.deadlineTime || ''}`;
            }

            // Mühendis ana sayfasındaysak kilit durumunu denetle (reddedilen modda değilsek)
            if ((page === "index.html" || page === "") && !isEditingRejectedReport) {
                checkReportLockState();
            }
        })
        .catch(err => console.error("Dönem yükleme hatası:", err));
    }

    function formatTurkishDate(dateStr) {
        if (!dateStr) return "";
        const parts = dateStr.split("-");
        if (parts.length !== 3) return dateStr;
        const year = parts[0];
        const month = parts[1];
        const day = parts[2];
        const months = ["Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"];
        return `${parseInt(day)} ${months[parseInt(month) - 1]} ${year}`;
    }

    if (currentWeekTitle || remainingTimeText) {
        loadCurrentPeriod();
    }

    // 4. MÜHENDİS ANA SAYFA LOGIC (index.html)
    const projectSelect = document.getElementById("projectSelect");
    const newProjectInput = document.getElementById("newProjectInput");
    const btnCreateNewProject = document.getElementById("btnCreateNewProject");
    const taskListContainer = document.getElementById("taskListContainer");
    const taskDescInput = document.getElementById("taskDescInput");
    const btnAddTask = document.getElementById("btnAddTask");
    const taskItemsTableBody = document.getElementById("taskItemsTableBody");
    
    // Geri çekme, Ön izleme ve Onay butonları
    const btnPreviewReport = document.getElementById("btnPreviewReport");
    const btnSubmit = document.getElementById("btnSubmit");
    const withdrawBanner = document.getElementById("withdrawBanner");
    const btnWithdraw = document.getElementById("btnWithdraw");
    
    // Reddedilen rapor bildirim elemanları
    const rejectionNoteAlert = document.getElementById("rejectionNoteAlert");
    const rejectionNoteText = document.getElementById("rejectionNoteText");

    // Rapor Ön İzleme Modal Elemanları
    const previewModal = document.getElementById("previewModal");
    const modalReportContent = document.getElementById("modalReportContent");
    const btnModalClose = document.getElementById("btnModalClose");
    const btnModalCloseCross = document.getElementById("btnModalCloseCross");
    const btnModalSubmit = document.getElementById("btnModalSubmit");

    // Reddedilen Rapor Düzenleme Akışı Kontrolü (Seçenek A)
    function checkRejectedReportEditMode() {
        if (!editReportId) return;

        isEditingRejectedReport = true;
        currentReportId = editReportId;

        // 1. Rapor detayını çek
        fetch(`${API_BASE}/reports/${editReportId}`, {
            method: "GET",
            headers: getHeaders()
        })
        .then(res => {
            if (!res.ok) throw new Error("Reddedilen rapor bilgisi alınamadı!");
            return res.json();
        })
        .then(report => {
            currentWeekNum = report.weekNumber;
            currentYearNum = report.reportYear;

            // Üst kısımdaki dönem başlığını reddedilen raporun dönemine göre doldur
            if (currentWeekTitle) currentWeekTitle.textContent = `${report.weekNumber}. Hafta (Revize Ediliyor)`;
            if (currentWeekRange) {
                currentWeekRange.textContent = `${formatTurkishDate(report.weekStartDate)} - ${formatTurkishDate(report.weekEndDate)}`;
            }

            // Şefin Red Notu kutusunu göster ve doldur
            if (rejectionNoteAlert && rejectionNoteText) {
                rejectionNoteText.textContent = `Şefin Red Notu: ${report.rejectionNote || 'Not yazılmamış.'}`;
                rejectionNoteAlert.classList.remove("hidden");
            }

            // Düzenleme modunda olduğu için kilitleri aç
            isReportLocked = false;
            enableTaskInputs();

            // 2. Raporun maddelerini çek ve canlı tabloya yükle
            loadRejectedReportTasks(editReportId);
        })
        .catch(err => console.error("Reddedilen rapor düzenleme yükleme hatası:", err));
    }

    function loadRejectedReportTasks(reportId) {
        if (!taskListContainer) return;
        taskListContainer.classList.remove("hidden");

        fetch(`${API_BASE}/tasks/report/${reportId}`, {
            method: "GET",
            headers: getHeaders()
        })
        .then(res => res.json())
        .then(tasks => {
            loadedTasksList = tasks;
            renderTasksTable(tasks);
        })
        .catch(err => console.error("Rapor maddeleri yüklenemedi:", err));
    }

    // Rapor Kilit & Geri Çekme Kontrolü
    function checkReportLockState() {
        if (!currentWeekNum) return;
        const userId = localStorage.getItem("userId");

        fetch(`${API_BASE}/reports?engineerId=${userId}&weekNumber=${currentWeekNum}`, {
            method: "GET",
            headers: getHeaders()
        })
        .then(res => res.json())
        .then(reports => {
            const report = reports.find(r => r.weekNumber === currentWeekNum && r.reportYear === currentYearNum);
            
            if (report) {
                currentReportId = report.id;
                if (report.status > 0) {
                    isReportLocked = true;
                    disableTaskInputs();
                    
                    // Sadece status == 1 (Onayda) iken geri çekme butonunu göster
                    if (report.status === 1) {
                        if (withdrawBanner) withdrawBanner.classList.remove("hidden");
                    } else {
                        if (withdrawBanner) withdrawBanner.classList.add("hidden");
                    }
                } else {
                    isReportLocked = false;
                    enableTaskInputs();
                    if (withdrawBanner) withdrawBanner.classList.add("hidden");
                }
            } else {
                currentReportId = null;
                isReportLocked = false;
                enableTaskInputs();
                if (withdrawBanner) withdrawBanner.classList.add("hidden");
            }
        })
        .catch(err => console.error("Kilit durumu kontrolü hatası:", err));
    }

    function disableTaskInputs() {
        if (taskDescInput) taskDescInput.disabled = true;
        if (btnAddTask) {
            btnAddTask.disabled = true;
            btnAddTask.classList.add("opacity-50", "cursor-not-allowed");
        }
        if (projectSelect) projectSelect.disabled = true;
        if (newProjectInput) newProjectInput.disabled = true;
        if (btnCreateNewProject) {
            btnCreateNewProject.disabled = true;
            btnCreateNewProject.classList.add("opacity-50", "cursor-not-allowed");
        }
        if (btnPreviewReport) {
            btnPreviewReport.disabled = true;
            btnPreviewReport.classList.add("opacity-50", "cursor-not-allowed");
        }
        if (btnSubmit) {
            btnSubmit.disabled = true;
            btnSubmit.classList.add("opacity-50", "cursor-not-allowed");
        }
    }

    function enableTaskInputs() {
        if (taskDescInput) taskDescInput.disabled = false;
        if (btnAddTask) {
            btnAddTask.disabled = false;
            btnAddTask.classList.remove("opacity-50", "cursor-not-allowed");
        }
        if (projectSelect) projectSelect.disabled = false;
        if (newProjectInput) newProjectInput.disabled = false;
        if (btnCreateNewProject) {
            btnCreateNewProject.disabled = false;
            btnCreateNewProject.classList.remove("opacity-50", "cursor-not-allowed");
        }
        if (btnPreviewReport) {
            btnPreviewReport.disabled = false;
            btnPreviewReport.classList.remove("opacity-50", "cursor-not-allowed");
        }
        if (btnSubmit) {
            btnSubmit.disabled = false;
            btnSubmit.classList.remove("opacity-50", "cursor-not-allowed");
        }
    }

    // Taslağa Geri Çek Aksiyonu (POST /api/reports/{id}/withdraw)
    if (btnWithdraw) {
        btnWithdraw.addEventListener("click", () => {
            if (!currentReportId) return;
            if (!confirm("Raporu geri çekmek istediğinize emin misiniz? Yeniden taslak olarak düzenleyebilirsiniz.")) return;

            fetch(`${API_BASE}/reports/${currentReportId}/withdraw`, {
                method: "POST",
                headers: getHeaders()
            })
            .then(res => {
                if (!res.ok) {
                    return res.text().then(text => { throw new Error(text || "Rapor geri çekilemedi!"); });
                }
                return res.json();
            })
            .then(() => {
                alert("Rapor başarıyla taslak durumuna geri çekildi.");
                loadCurrentPeriod(); // Durumları yenile
                if (projectSelect && projectSelect.value) {
                    loadTasks(projectSelect.value);
                }
            })
            .catch(err => alert("Hata: " + err.message));
        });
    }

    // Projeleri Yükleme
    function loadProjects(selectId = "") {
        if (!projectSelect) return;
        fetch(`${API_BASE}/projects`, {
            method: "GET",
            headers: getHeaders()
        })
        .then(res => res.json())
        .then(projects => {
            projectSelect.innerHTML = '<option disabled selected value="">Devam eden projelerden birini seçin...</option>';
            projects.forEach(project => {
                const option = document.createElement("option");
                option.value = project.id;
                option.textContent = project.projectName;
                projectSelect.appendChild(option);
            });
            if (selectId) {
                projectSelect.value = selectId;
                loadTasks(selectId);
            }
        })
        .catch(err => console.error("Projeler yüklenemedi:", err));
    }

    if (page === "index.html" || page === "") {
        loadProjects();
        checkRejectedReportEditMode(); // Reddedilen rapor modunu kontrol et
    }

    // Proje Seçildiğinde Maddeleri Yükle
    if (projectSelect) {
        projectSelect.addEventListener("change", (e) => {
            const projectId = e.target.value;
            if (projectId) {
                // Eğer reddedilen bir rapor düzenleniyorsa, proje değiştirildiğinde raporun kendi maddeleri yerine o projeye ait bu haftanın maddelerini getireceğiz
                if (isEditingRejectedReport) {
                    loadTasks(projectId);
                } else {
                    loadTasks(projectId);
                }
            } else {
                if (taskListContainer) taskListContainer.classList.add("hidden");
            }
        });
    }

    // Proje Aktif Maddelerini Getirme (GET /api/tasks?projectId={id})
    function loadTasks(projectId) {
        if (!taskListContainer) return;
        taskListContainer.classList.remove("hidden");

        fetch(`${API_BASE}/tasks?projectId=${projectId}`, {
            method: "GET",
            headers: getHeaders()
        })
        .then(res => res.json())
        .then(tasks => {
            loadedTasksList = tasks;
            renderTasksTable(tasks);
        })
        .catch(err => console.error("Maddeler yüklenemedi:", err));
    }

    // Boş Rapor Kontrolü & Buton Aktiflik Durumu
    function updateReportActionButtonsState() {
        const hasTasks = loadedTasksList.length > 0;
        
        if (btnPreviewReport) {
            btnPreviewReport.disabled = !hasTasks || isReportLocked;
            if (!hasTasks || isReportLocked) {
                btnPreviewReport.classList.add("opacity-50", "cursor-not-allowed");
            } else {
                btnPreviewReport.classList.remove("opacity-50", "cursor-not-allowed");
            }
        }
        
        if (btnSubmit) {
            btnSubmit.disabled = !hasTasks || isReportLocked;
            if (!hasTasks || isReportLocked) {
                btnSubmit.classList.add("opacity-50", "cursor-not-allowed");
            } else {
                btnSubmit.classList.remove("opacity-50", "cursor-not-allowed");
            }
        }
    }

    function renderTasksTable(tasks) {
        if (!taskItemsTableBody) return;
        taskItemsTableBody.innerHTML = "";

        if (tasks.length === 0) {
            taskItemsTableBody.innerHTML = `<tr><td colspan="4" class="px-6 py-8 text-center text-secondary">Bu projeye ait henüz madde bulunmamaktadır. Yukarıdan yeni bir tane ekleyebilirsiniz.</td></tr>`;
            updateReportActionButtonsState();
            return;
        }

        let index = 1;
        tasks.forEach(task => {
            const tr = document.createElement("tr");
            tr.className = "hover:bg-surface-container-low transition-colors";

            const isCompleted = task.status === "COMPLETED";

            tr.innerHTML = `
                <td class="px-6 py-4 text-secondary font-bold">${index++}</td>
                <td class="px-6 py-4 text-on-surface font-semibold">${task.project.projectName}</td>
                <td class="px-6 py-4">
                    <input type="text" value="${task.description}" 
                           class="w-full bg-transparent border-none focus:ring-1 focus:ring-primary rounded px-2 py-1 text-sm font-medium" 
                           onblur="updateTaskDescription(${task.id}, this.value)" 
                           onkeydown="if(event.key==='Enter') { this.blur(); }"
                           ${isReportLocked ? 'disabled' : ''}>
                </td>
                <td class="px-6 py-4 text-right">
                    <div class="flex items-center justify-end gap-6">
                        <div class="inline-flex items-center gap-4">
                            <label class="inline-flex items-center gap-1.5 cursor-pointer text-xs font-semibold">
                                <input type="radio" name="status-${task.id}" value="IN_PROGRESS" 
                                       class="text-amber-500 focus:ring-0" 
                                       ${!isCompleted ? 'checked' : ''} 
                                       onchange="updateTaskStatus(${task.id}, 'IN_PROGRESS')"
                                       ${isReportLocked ? 'disabled' : ''}>
                                🟡 Devam Ediyor
                            </label>
                            <label class="inline-flex items-center gap-1.5 cursor-pointer text-xs font-semibold">
                                <input type="radio" name="status-${task.id}" value="COMPLETED" 
                                       class="text-green-600 focus:ring-0" 
                                       ${isCompleted ? 'checked' : ''} 
                                       onchange="updateTaskStatus(${task.id}, 'COMPLETED')"
                                       ${isReportLocked ? 'disabled' : ''}>
                                🟢 Tamamlandı
                            </label>
                        </div>
                        <button onclick="deleteTask(${task.id})" 
                                class="text-secondary hover:text-error transition-colors p-1" 
                                title="Sil"
                                ${isReportLocked ? 'disabled class="opacity-30 cursor-not-allowed"' : ''}>
                            <span class="material-symbols-outlined">delete</span>
                        </button>
                    </div>
                </td>
            `;
            taskItemsTableBody.appendChild(tr);
        });

        updateReportActionButtonsState();
    }

    // Yeni Madde Ekleme (POST /api/tasks)
    if (btnAddTask) {
        btnAddTask.addEventListener("click", () => {
            const projectId = projectSelect.value;
            const description = taskDescInput.value.trim();

            if (!projectId) {
                alert("Lütfen önce bir proje seçiniz!");
                return;
            }
            if (!description) {
                alert("Lütfen madde açıklaması giriniz!");
                return;
            }

            fetch(`${API_BASE}/tasks`, {
                method: "POST",
                headers: getHeaders(),
                body: JSON.stringify({
                    project: { id: parseInt(projectId) },
                    description: description
                })
            })
            .then(res => {
                if (!res.ok) throw new Error("Madde eklenemedi!");
                return res.json();
            })
            .then(() => {
                taskDescInput.value = "";
                // Eğer reddedilen bir rapor düzenleniyorsa, listeyi rapor ID'sine göre de yenileyebiliriz, 
                // ama en doğrusu aktif proje üzerinden maddeleri getirmektir.
                loadTasks(projectId);
            })
            .catch(err => alert("Hata: " + err.message));
        });
    }

    // Madde Açıklaması Güncelleme (PUT /api/tasks/{id})
    window.updateTaskDescription = function(taskId, newDesc) {
        if (!newDesc.trim()) {
            alert("Açıklama boş bırakılamaz!");
            return;
        }
        fetch(`${API_BASE}/tasks/${taskId}`, {
            method: "PUT",
            headers: getHeaders(),
            body: JSON.stringify({ description: newDesc.trim() })
        })
        .then(res => {
            if (!res.ok) throw new Error("Açıklama güncellenemedi!");
            return res.json();
        })
        .then(updatedTask => {
            console.log(`Task ${taskId} description updated.`);
            // Local listeyi de güncelle
            const t = loadedTasksList.find(item => item.id === taskId);
            if (t) t.description = updatedTask.description;
        })
        .catch(err => alert("Hata: " + err.message));
    };

    // Madde Durumu Güncelleme (PUT /api/tasks/{id})
    window.updateTaskStatus = function(taskId, newStatus) {
        fetch(`${API_BASE}/tasks/${taskId}`, {
            method: "PUT",
            headers: getHeaders(),
            body: JSON.stringify({ status: newStatus })
        })
        .then(res => {
            if (!res.ok) throw new Error("Durum güncellenemedi!");
            return res.json();
        })
        .then(updatedTask => {
            console.log(`Task ${taskId} status updated to ${newStatus}.`);
            // Local listeyi de güncelle
            const t = loadedTasksList.find(item => item.id === taskId);
            if (t) t.status = updatedTask.status;
        })
        .catch(err => alert("Hata: " + err.message));
    };

    // Madde Silme (DELETE /api/tasks/{id})
    window.deleteTask = function(taskId) {
        if (!confirm("Bu iş maddesini silmek istediğinize emin misiniz?")) return;

        fetch(`${API_BASE}/tasks/${taskId}`, {
            method: "DELETE",
            headers: getHeaders()
        })
        .then(res => {
            if (!res.ok) throw new Error("Madde silinemedi!");
            
            // Local listeden çıkar ve tabloyu yeniden render et
            loadedTasksList = loadedTasksList.filter(item => item.id !== taskId);
            
            if (projectSelect && projectSelect.value) {
                renderTasksTable(loadedTasksList);
            } else if (isEditingRejectedReport) {
                loadRejectedReportTasks(editReportId);
            }
        })
        .catch(err => alert("Hata: " + err.message));
    };

    // Yeni Proje Oluşturma (POST /api/projects)
    if (btnCreateNewProject) {
        btnCreateNewProject.addEventListener("click", () => {
            const name = newProjectInput.value.trim();
            if (!name) {
                alert("Lütfen yeni proje adını giriniz!");
                return;
            }

            fetch(`${API_BASE}/projects`, {
                method: "POST",
                headers: getHeaders(),
                body: JSON.stringify({
                    projectName: name,
                    status: 0,
                    displayOrder: 10
                })
            })
            .then(res => {
                if (!res.ok) throw new Error("Yeni proje oluşturulamadı!");
                return res.json();
            })
            .then(newProj => {
                alert("Yeni proje başarıyla eklendi.");
                newProjectInput.value = "";
                // Tab değiştir
                switchTab('existing');
                // Projeleri yenile ve otomatik olarak yeni projeyi seçtir
                loadProjects(newProj.id);
            })
            .catch(err => alert("Hata: " + err.message));
        });
    }

    // 4.1. MODAL ÖN İZLEME VE ONAYLAMA SÜRECİ
    function openPreviewModal() {
        if (!previewModal || !modalReportContent) return;

        fetch(`${API_BASE}/tasks`, {
            method: "GET",
            headers: getHeaders()
        })
        .then(res => res.json())
        .then(tasks => {
            const engineerName = fullName || "Mühendis";
            const weekStr = currentWeekNum ? `${currentWeekNum}. Hafta` : "--. Hafta";
            const dateRangeText = currentWeekRange ? currentWeekRange.textContent : "Tarih bilgisi yok";

            // Group all tasks by project
            const projectGroups = {};
            tasks.forEach(task => {
                const projName = task.project.projectName;
                if (!projectGroups[projName]) {
                    projectGroups[projName] = [];
                }
                projectGroups[projName].push(task.description);
            });

            let completedHtml = "";
            Object.keys(projectGroups).forEach(projName => {
                completedHtml += `<p class="font-bold text-on-surface mt-2 mb-1">${projName};</p>`;
                completedHtml += `<ul class="list-disc pl-5 space-y-1 mb-2">`;
                projectGroups[projName].forEach(desc => {
                    completedHtml += `<li class="text-on-surface text-sm">• ${desc}</li>`;
                });
                completedHtml += `</ul>`;
            });

            const nameParts = (engineerName).trim().split(/\s+/);
            const soyadi = nameParts.length > 1 ? nameParts.pop() : "";
            const adi = nameParts.join(" ");

            modalReportContent.innerHTML = `
                <div class="space-y-1 mb-4 text-sm text-on-surface">
                    <p><span class="font-bold">Adı :</span> ${adi}</p>
                    <p><span class="font-bold">Soyadı :</span> ${soyadi}</p>
                    <p><span class="font-bold">Başlangıç - Bitiş :</span> ${dateRangeText}</p>
                    <p><span class="font-bold">Hafta :</span> ${currentWeekNum || ""}</p>
                </div>
                
                <h3 class="font-headline font-bold text-base text-primary uppercase text-center border-b border-outline-variant pb-1 my-4">YAPILAN ÇALIŞMALAR</h3>
                ${completedHtml || '<p class="text-xs text-secondary italic pl-2">Kayıtlı çalışma bulunmamaktadır.</p>'}
            `;

            previewModal.classList.remove("hidden");
        })
        .catch(err => {
            console.error("Ön izleme yüklenemedi:", err);
            alert("Ön izleme verileri yüklenirken hata oluştu.");
        });
    }

    function closePreviewModal() {
        if (previewModal) previewModal.classList.add("hidden");
    }

    if (btnPreviewReport) {
        btnPreviewReport.addEventListener("click", openPreviewModal);
    }

    if (btnModalClose) btnModalClose.addEventListener("click", closePreviewModal);
    if (btnModalCloseCross) btnModalCloseCross.addEventListener("click", closePreviewModal);

    // Nihai Onay Gönderme İşlemi (POST /api/reports/submit veya PATCH /status?status=1)
    function submitReportFinalAction() {
        closePreviewModal();

        // Eğer reddedilen bir rapor düzenleniyorsa PATCH status=1 yapacağız
        if (isEditingRejectedReport && currentReportId) {
            fetch(`${API_BASE}/reports/${currentReportId}/status?status=1`, {
                method: "PATCH",
                headers: getHeaders()
            })
            .then(res => {
                if (!res.ok) throw new Error("Rapor şefe yeniden gönderilemedi!");
                return res.json();
            })
            .then(() => {
                alert("Reddedilen raporunuz düzeltildi ve başarıyla şefe yeniden gönderildi.");
                window.location.href = "index.html"; // Parametreyi temizleyip sayfayı yenile
            })
            .catch(err => alert("Hata: " + err.message));
        } else {
            // Normal yeni rapor gönderim akışı
            fetch(`${API_BASE}/reports/submit`, {
                method: "POST",
                headers: getHeaders(),
                body: JSON.stringify({
                    newProjectName: "",
                    content: "Haftalık iş maddeleri onaya gönderildi."
                })
            })
            .then(response => {
                if (!response.ok) {
                    return response.text().then(text => { throw new Error(text || "Rapor şef onayına gönderilemedi!"); });
                }
                return response.json();
            })
            .then(() => {
                alert("Raporunuz başarıyla şefin onayına gönderildi.");
                window.location.reload();
            })
            .catch(err => alert("Hata: " + err.message));
        }
    }

    if (btnModalSubmit) {
        btnModalSubmit.addEventListener("click", submitReportFinalAction);
    }

    if (btnSubmit) {
        btnSubmit.addEventListener("click", () => {
            if (!confirm("Raporunuz şef onayına gönderilecektir. Emin misiniz?")) return;
            submitReportFinalAction();
        });
    }

    // 5. MÜHENDİS ARŞİV MANTIĞI (engineer-archive.html)
    const weekFilter = document.getElementById("weekFilter");
    const reportTableBody = document.getElementById("reportTableBody");

    function loadEngineerReports(weekNumber = "") {
        const userId = localStorage.getItem("userId");
        let url = `${API_BASE}/reports?engineerId=${userId}`;
        if (weekNumber) {
            url += `&weekNumber=${weekNumber}`;
        }

        fetch(url, {
            method: "GET",
            headers: getHeaders()
        })
        .then(res => res.json())
        .then(reports => {
            renderEngineerTable(reports);
        })
        .catch(err => console.error("Raporlar yüklenemedi:", err));
    }

    function renderEngineerTable(reports) {
        if (!reportTableBody) return;
        reportTableBody.innerHTML = "";

        if (reports.length === 0) {
            reportTableBody.innerHTML = `<tr><td colspan="5" class="px-6 py-8 text-center text-secondary">Rapor bulunamadı.</td></tr>`;
            updateStats(0, 0, 0);
            return;
        }

        let approvedCount = 0;
        let draftCount = 0;

        reports.forEach(report => {
            if (report.status === 2 || report.status === 3) approvedCount++;
            if (report.status === 0) draftCount++;

            const tr = document.createElement("tr");
            tr.className = "hover:bg-surface-container-low transition-colors";

            let statusBadge = "";
            let editActionHtml = "";
            
            if (report.status === 0) {
                if (report.rejectionNote) {
                    statusBadge = `<span class="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium bg-red-100 text-red-800">Reddedildi</span>`;
                    editActionHtml = `
                        <button onclick="editRejectedReport(${report.id})" class="px-2 py-1 text-xs text-white bg-error hover:bg-error/90 rounded transition-all font-bold uppercase" title="Düzenle ve Yeniden Gönder">
                            Düzenle ve Yeniden Gönder
                        </button>
                    `;
                } else {
                    statusBadge = `<span class="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium bg-gray-100 text-gray-800">Taslak</span>`;
                }
            } else if (report.status === 1) {
                statusBadge = `<span class="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium bg-blue-100 text-blue-800">Onay Bekliyor</span>`;
            } else if (report.status === 2 || report.status === 3) {
                statusBadge = `<span class="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium bg-green-100 text-green-800">Onaylandı</span>`;
            }

            const dateRange = `${report.weekStartDate} - ${report.weekEndDate}`;
            
            let noteHtml = "";
            if (report.rejectionNote) {
                noteHtml = `<div class="text-xs text-error mt-1 font-semibold">Red Sebebi: ${report.rejectionNote}</div>`;
            }

            tr.innerHTML = `
                <td class="px-6 py-4 font-bold text-on-surface">${report.weekNumber}. Hafta</td>
                <td class="px-6 py-4 text-secondary">${dateRange}</td>
                <td class="px-6 py-4">${report.reportYear} Yılı Raporu</td>
                <td class="px-6 py-4">
                    ${statusBadge}
                    ${noteHtml}
                </td>
                <td class="px-6 py-4 text-right space-x-2">
                    ${editActionHtml}
                    ${report.filePath ? `
                        <button onclick="downloadReport(${report.id}, 'Hafta-${report.weekNumber}-Rapor.docx')" class="text-secondary hover:text-primary transition-colors p-1" title="İndir">
                            <span class="material-symbols-outlined">download</span>
                        </button>
                    ` : ""}
                    ${report.status === 0 && !report.rejectionNote ? `
                        <button onclick="deleteReport(${report.id})" class="text-secondary hover:text-error transition-colors p-1" title="Sil">
                            <span class="material-symbols-outlined">delete</span>
                        </button>
                    ` : ""}
                </td>
            `;
            reportTableBody.appendChild(tr);
        });

        updateStats(reports.length, approvedCount, draftCount);
    }

    window.editRejectedReport = function(reportId) {
        window.location.href = `index.html?editReportId=${reportId}`;
    };

    function updateStats(total, approved, draft) {
        const statTotal = document.getElementById("statTotal");
        const statApproved = document.getElementById("statApproved");
        const statDraft = document.getElementById("statDraft");

        if (statTotal) statTotal.textContent = total;
        if (statApproved) statApproved.textContent = approved;
        if (statDraft) statDraft.textContent = draft;
    }

    if (weekFilter) {
        weekFilter.addEventListener("change", (e) => {
            const val = e.target.value;
            loadEngineerReports(val ? parseInt(val) : "");
        });
        loadEngineerReports("");
    }

    // Global exposed functions for inline onclick handlers
    window.downloadReport = function(reportId, fileName) {
        fetch(`${API_BASE}/reports/${reportId}/download`, {
            method: "GET",
            headers: getHeaders()
        })
        .then(response => {
            if (!response.ok) throw new Error("Dosya indirilemedi!");
            return response.blob();
        })
        .then(blob => {
            const url = window.URL.createObjectURL(blob);
            const a = document.createElement('a');
            a.href = url;
            a.download = fileName || `Rapor-${reportId}.docx`;
            document.body.appendChild(a);
            a.click();
            a.remove();
            window.URL.revokeObjectURL(url);
        })
        .catch(err => alert("Hata: " + err.message));
    };

    window.deleteReport = function(reportId) {
        if (!confirm("Bu raporu silmek istediğinize emin misiniz?")) return;
        fetch(`${API_BASE}/reports/${reportId}`, {
            method: "DELETE",
            headers: getHeaders()
        })
        .then(response => {
            if (!response.ok) throw new Error("Rapor silinemedi!");
            alert("Rapor silindi.");
            loadEngineerReports(weekFilter ? weekFilter.value : "");
        })
        .catch(err => alert("Hata: " + err.message));
    };

    // 6. ŞEF MANTIĞI (chief.html & chief-archive.html)
    const weekSelect = document.getElementById("weekSelect");
    const engineerSearchInput = document.getElementById("engineerSearchInput");
    const chiefReportTableBody = document.getElementById("chiefReportTableBody");
    const btnBulkApprove = document.getElementById("btnBulkApprove");

    function loadChiefReports(weekNumber = "", searchQuery = "") {
        const userId = localStorage.getItem("userId");
        let url = `${API_BASE}/reports?chiefId=${userId}`;
        if (weekNumber) {
            url += `&weekNumber=${weekNumber}`;
        }

        fetch(url, {
            method: "GET",
            headers: getHeaders()
        })
        .then(res => res.json())
        .then(reports => {
            let visibleReports = [];

            if (page === "chief.html") {
                visibleReports = reports.filter(r => r.status === 1);
            } else if (page === "chief-archive.html") {
                visibleReports = reports.filter(r => r.status === 2 || r.status === 3 || r.status === 0);
            } else {
                visibleReports = reports.filter(r => r.status > 0);
            }

            const filteredReports = visibleReports.filter(r => {
                if (!searchQuery) return true;
                const q = searchQuery.toLowerCase();
                return r.engineer.fullName.toLowerCase().includes(q) || 
                       r.engineer.sicilNo.includes(q);
            });

            renderChiefTable(filteredReports);
        })
        .catch(err => console.error("Şef raporları yüklenemedi:", err));
    }

    function renderChiefTable(reports) {
        if (!chiefReportTableBody) return;
        chiefReportTableBody.innerHTML = "";

        if (reports.length === 0) {
            chiefReportTableBody.innerHTML = `<tr><td colspan="6" class="px-6 py-8 text-center text-secondary">Rapor bulunamadı.</td></tr>`;
            updateChiefStats(0, 0);
            return;
        }

        let pendingCount = 0;
        let approvedCount = 0;

        reports.forEach(report => {
            if (report.status === 1) pendingCount++;
            if (report.status === 2 || report.status === 3) approvedCount++;

            const tr = document.createElement("tr");
            tr.className = "hover:bg-surface-container-low transition-colors";

            let actionHtml = "";
            if (report.status === 1) {
                actionHtml = `
                    <button onclick="updateStatus(${report.id}, 0)" class="px-2 py-1 text-xs border border-error text-error rounded hover:bg-error hover:text-white transition-all font-bold uppercase">Reddet</button>
                    <button onclick="updateStatus(${report.id}, 2)" class="px-2 py-1 text-xs text-white bg-primary-container hover:bg-primary rounded transition-all font-bold uppercase">Onayla</button>
                `;
            } else if (report.status === 2 || report.status === 3) {
                actionHtml = `
                    <span class="inline-flex items-center text-xs text-green-700 font-bold uppercase">
                        <span class="material-symbols-outlined text-[16px] mr-1">check_circle</span> Onaylandı
                    </span>
                `;
            } else if (report.status === 0) {
                actionHtml = `
                    <span class="inline-flex items-center text-xs text-red-600 font-bold uppercase">
                        <span class="material-symbols-outlined text-[16px] mr-1">cancel</span> Reddedildi (Taslak)
                    </span>
                `;
            }

            const initials = report.engineer.fullName.split(" ").map(n => n[0]).join("").substring(0, 2).toUpperCase();
            const dateRange = `${report.weekStartDate} - ${report.weekEndDate}`;

            tr.innerHTML = `
                <td class="px-6 py-4 flex items-center">
                    <div class="w-8 h-8 rounded-full bg-primary/10 text-primary mr-3 flex items-center justify-center font-bold text-xs border border-primary/20">${initials}</div>
                    <span class="font-semibold text-on-surface">${report.engineer.fullName}</span>
                </td>
                <td class="px-6 py-4 text-secondary">${report.engineer.sicilNo}</td>
                <td class="px-6 py-4 text-on-surface">${report.weekNumber}. Hafta</td>
                <td class="px-6 py-4 text-secondary">${dateRange}</td>
                <td class="px-6 py-4">
                    ${report.status === 0 ? `<span class="px-2 py-1 text-xs font-semibold rounded bg-red-100 text-red-800">Taslak / Red</span>` : ""}
                    ${report.status === 1 ? `<span class="px-2 py-1 text-xs font-semibold rounded bg-blue-100 text-blue-800">Onay Bekliyor</span>` : ""}
                    ${(report.status === 2 || report.status === 3) ? `<span class="px-2 py-1 text-xs font-semibold rounded bg-green-100 text-green-800">Onaylandı</span>` : ""}
                </td>
                <td class="px-6 py-4 text-right space-x-2">
                    ${report.filePath ? `
                        <button onclick="downloadReport(${report.id}, 'Rapor-${report.engineer.fullName}-${report.weekNumber}.docx')" class="text-secondary hover:text-primary transition-colors p-1" title="İndir">
                            <span class="material-symbols-outlined">download</span>
                        </button>
                    ` : ""}
                    ${actionHtml}
                </td>
            `;
            chiefReportTableBody.appendChild(tr);
        });

        updateChiefStats(pendingCount, approvedCount);
    }

    function updateChiefStats(pending, approved) {
        const statPending = document.getElementById("statPendingCount");
        const statApproved = document.getElementById("statApprovedCount");

        if (statPending) statPending.textContent = pending;
        if (statApproved) statApproved.textContent = approved;
    }

    window.updateStatus = function(reportId, newStatus) {
        let confirmMsg = "";
        let rejectionNoteVal = "";

        if (newStatus === 2 || newStatus === 3) confirmMsg = "Bu raporu onaylamak istediğinize emin misiniz?";
        else if (newStatus === 0) {
            confirmMsg = "Bu raporu revize edilmesi için reddetmek istediğinize emin misiniz?";
        }

        if (confirmMsg && !confirm(confirmMsg)) return;

        if (newStatus === 0) {
            rejectionNoteVal = prompt("Lütfen mühendise iletilecek Red Sebebini / Notunu yazınız:");
            if (rejectionNoteVal === null) return; // İptal edildi
            if (rejectionNoteVal.trim() === "") {
                alert("Red sebebi boş bırakılamaz!");
                return;
            }
        }

        let url = `${API_BASE}/reports/${reportId}/status?status=${newStatus}`;
        if (rejectionNoteVal) {
            url += `&rejectionNote=${encodeURIComponent(rejectionNoteVal)}`;
        }

        fetch(url, {
            method: "PATCH",
            headers: getHeaders()
        })
        .then(response => {
            if (!response.ok) throw new Error("Rapor durumu güncellenemedi!");
            return response.json();
        })
        .then(() => {
            alert("Rapor durumu güncellendi.");
            const weekVal = weekSelect ? weekSelect.value : "";
            const queryVal = engineerSearchInput ? engineerSearchInput.value : "";
            loadChiefReports(weekVal, queryVal);
        })
        .catch(err => alert("Hata: " + err.message));
    };

    if (weekSelect) {
        weekSelect.addEventListener("change", (e) => {
            const val = e.target.value;
            loadChiefReports(val ? parseInt(val) : "", engineerSearchInput ? engineerSearchInput.value : "");
        });
    }

    if (engineerSearchInput) {
        engineerSearchInput.addEventListener("input", (e) => {
            const val = weekSelect ? weekSelect.value : "";
            loadChiefReports(val ? parseInt(val) : "", e.target.value);
        });
    }

    if (btnBulkApprove) {
        btnBulkApprove.addEventListener("click", () => {
            if (!confirm("Tüm bekleyen raporları toplu onaylamak istediğinize emin misiniz?")) return;

            const userId = localStorage.getItem("userId");
            fetch(`${API_BASE}/reports?chiefId=${userId}`, {
                method: "GET",
                headers: getHeaders()
            })
            .then(res => res.json())
            .then(reports => {
                const pending = reports.filter(r => r.status === 1);
                if (pending.length === 0) {
                    alert("Onaylanacak bekleyen rapor bulunamadı.");
                    return;
                }

                const promises = pending.map(r => 
                    fetch(`${API_BASE}/reports/${r.id}/status?status=2`, {
                        method: "PATCH",
                        headers: getHeaders()
                    })
                );

                Promise.all(promises)
                .then(() => {
                    alert("Tüm bekleyen raporlar başarıyla onaylandı!");
                    const weekVal = weekSelect ? weekSelect.value : "";
                    const queryVal = engineerSearchInput ? engineerSearchInput.value : "";
                    loadChiefReports(weekVal, queryVal);
                })
                .catch(err => {
                    console.error("Toplu onaylama hatası:", err);
                    alert("Bazı raporlar onaylanırken hata oluştu.");
                });
            });
        });
    }

    // Initial load for chief page
    if (chiefReportTableBody) {
        loadChiefReports("", "");
    }

    // 7. Şef Deadline/Güncelleme Ayarları
    const deadlineDaySelect = document.getElementById("deadlineDaySelect");
    const deadlineTimeInput = document.getElementById("deadlineTimeInput");
    const btnUpdateDeadline = document.getElementById("btnUpdateDeadline");

    if (btnUpdateDeadline) {
        btnUpdateDeadline.addEventListener("click", () => {
            const dayOfWeek = deadlineDaySelect.value;
            const time = deadlineTimeInput.value;

            if (!dayOfWeek || !time) {
                alert("Lütfen teslim günü ve saatini seçiniz!");
                return;
            }

            if (!confirm("Teslim günü değiştirilecek ve tüm mühendislere e-posta gönderilecek. Onaylıyor musunuz?")) {
                return;
            }

            fetch(`${API_BASE}/settings/due-day`, {
                method: "PUT",
                headers: getHeaders(),
                body: JSON.stringify({ dayOfWeek, time })
            })
            .then(response => {
                if (!response.ok) {
                    return response.text().then(text => { throw new Error(text || "Ayarlar güncellenemedi!"); });
                }
                return response.text();
            })
            .then(msg => {
                alert(msg || "Son teslim günü başarıyla güncellendi.");
                loadCurrentPeriod();
            })
            .catch(err => alert("Hata: " + err.message));
        });
    }

    if (deadlineDaySelect && deadlineTimeInput) {
        fetch(`${API_BASE}/settings/current-period`, {
            method: "GET",
            headers: getHeaders()
        })
        .then(res => res.json())
        .then(data => {
            deadlineDaySelect.value = data.deadlineDay;
            deadlineTimeInput.value = data.deadlineTime;
        })
        .catch(err => console.error("Mevcut deadline yüklenemedi:", err));
    }
});
