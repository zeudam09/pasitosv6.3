package com.pasitos.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

class MainVm(app: Application) : AndroidViewModel(app) {
    private val repo = Repo(app)
    val days = repo.days

    var restLeft by mutableIntStateOf(repo.restLeft())
        private set
    var tracking by mutableStateOf(repo.tracking)
        private set
    var noticeFail by mutableStateOf(false)
        private set
    var plan by mutableStateOf<PlanInfo?>(repo.planInfo())
        private set
    var diag by mutableStateOf(repo.diagnostic())
        private set
    var altMode by mutableStateOf(repo.altMode)
        private set

    fun refresh() {
        viewModelScope.launch {
            repo.sync()
            repo.ensureToday()
            // El conteo arranca solo al entrar a la app (si hay permiso), salvo que el usuario lo haya detenido
            if (!repo.tracking && !repo.userStopped && repo.hasPermission() && repo.start()) {
                repo.primeBaseline()
            }
            altMode = repo.altMode
            restLeft = repo.restLeft()
            tracking = repo.tracking
            plan = repo.planInfo()
            diag = repo.diagnostic()
            repo.resumeService()
        }
    }

    fun toggleTracking() {
        if (repo.tracking) {
            repo.stop()
            tracking = false
            noticeFail = false
        } else {
            tracking = true      // respuesta inmediata: el boton cambia al tocarlo
            noticeFail = false
            viewModelScope.launch {
                if (repo.start()) {
                    altMode = repo.altMode
                    repo.primeBaseline()
                } else {
                    tracking = false
                    noticeFail = true
                }
            }
        }
    }

    fun applyPlan(p: PlanResult) {
        viewModelScope.launch {
            repo.savePlan(p)
            plan = repo.planInfo()
        }
    }

    fun refreshDiag() {
        diag = repo.diagnostic()
    }

    fun changeAltMode(on: Boolean) {
        repo.setAltMode(on)
        altMode = on
        diag = repo.diagnostic()
    }

    fun clearPlan() {
        repo.clearPlan()
        plan = null
    }

    fun wipeData() {
        viewModelScope.launch {
            repo.wipeAll()
            repo.ensureToday()
            restLeft = repo.restLeft()
            tracking = repo.tracking
            plan = null
            noticeFail = false
            altMode = repo.altMode
            diag = repo.diagnostic()
            refresh()
        }
    }

    fun useRest() {
        viewModelScope.launch {
            repo.useRest()
            restLeft = repo.restLeft()
        }
    }
}

class MainActivity : ComponentActivity() {
    private val vm: MainVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Lang.init(this)
        scheduleSync(this)
        BillingManager.get(this).connect()
        if (!BillingManager.cachedPremium(this)) Ads.start(this)
        setContent { PasitosTheme { App(vm) } }
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
    }
}
