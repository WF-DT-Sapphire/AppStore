package app.grapheneos.apps.ui

import android.annotation.SuppressLint
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isGone
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import androidx.viewbinding.ViewBinding
import app.grapheneos.apps.NavGraphDirections
import app.grapheneos.apps.R
import app.grapheneos.apps.core.PackageState
import app.grapheneos.apps.core.startPackageInstallFromUi
import app.grapheneos.apps.core.pkgManager
import app.grapheneos.apps.util.appDetailsIntent
import app.grapheneos.apps.databinding.PackageListItemBinding
import app.grapheneos.apps.util.maybeSetText
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.RoundedCorners

class ViewBindingVH<T : ViewBinding>(val binding: T) : ViewHolder(binding.root)

class PackageListAdapter(val fragment: Fragment) : RecyclerView.Adapter<ViewBindingVH<PackageListItemBinding>>() {
    init {
        setHasStableIds(true)
    }
    var list = emptyList<PackageState>(); private set
    @SuppressLint("NotifyDataSetChanged")
    fun updateList(v: List<PackageState>) {
        list = v
        notifyDataSetChanged()
    }

    fun updateItem(v: PackageState) {
        val idx = list.indexOfFirst { it === v }
        if (idx >= 0) {
            notifyItemChanged(idx)
        }
    }

    override fun onBindViewHolder(holder: ViewBindingVH<PackageListItemBinding>, position: Int) {
        val item = list[position]

        holder.binding.set(fragment, item)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        PackageListItemBinding.inflate(fragment.layoutInflater, parent,false).let { binding ->
            binding.setOnClickListener(fragment)
            ViewBindingVH(binding)
        }

    override fun getItemId(position: Int) = list[position].id

    override fun getItemCount() = list.size

    fun setupRecyclerView(rv: RecyclerView, setupWindowInsetsListener: Boolean = true) {
        rv.layoutManager = LinearLayoutManager(rv.context)
        rv.adapter = this
        // item onClick becomes unreliable when item is updating if itemAnimator is set
        rv.itemAnimator = null

        if (setupWindowInsetsListener) {
            ViewCompat.setOnApplyWindowInsetsListener(rv) { v, insets ->
                val paddingInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                v.updatePadding(bottom = paddingInsets.bottom)
                insets
            }
        }
    }
}

fun PackageListItemBinding.set(fragment: Fragment, pkgState: PackageState) {
    val rPackage = pkgState.rPackage

    val commonProps = rPackage.common
    val iconSha256 = commonProps.iconSha256
    if (iconSha256 != null && pkgIcon.tag != iconSha256) {
        val url = VerifiedUrl(checkNotNull(commonProps.iconUrl), commonProps.iconSize, iconSha256)

        Glide.with(fragment)
            .load(url)
            .placeholder(R.drawable.ic_placeholder_app_icon)
            .centerInside()
            .transform(RoundedCorners(20))
            .into(pkgIcon)
    }

    if (iconSha256 == null) {
        pkgIcon.setImageResource(R.drawable.ic_placeholder_app_icon)
    }

    pkgIcon.tag = iconSha256

    this.pkgName.maybeSetText(rPackage.label)

    publisher.maybeSetText(rPackage.source.uiName)


    if (fragment is UpdatesScreen && pkgState.status() == PackageState.Status.OUT_OF_DATE) {
        status.maybeSetText(pkgState.getDownloadSizeUiString())
    } else {
        status.maybeSetText(pkgState.statusString(status.context))
    }

    val installTask = pkgState.installTask
    val isInstalling = pkgState.status() == app.grapheneos.apps.core.PackageState.Status.INSTALLING
    if (isInstalling) {
        installProgress.isGone = false
        if (installTask != null && installTask.state == app.grapheneos.apps.core.InstallTask.STATE_DOWNLOADING) {
            val total = installTask.downloadTotal.get()
            val progress = installTask.downloadProgress.get()
            if (total > 0L) {
                installProgress.isIndeterminate = false
                installProgress.max = 1000
                installProgress.setProgressCompat(((progress.toDouble() / total.toDouble()) * 1000.0).toInt().coerceIn(0, 1000), true)
            } else {
                installProgress.isIndeterminate = true
            }
        } else {
            installProgress.isIndeterminate = true
        }
    } else {
        installProgress.isGone = true
        installProgress.setProgressCompat(0, false)
    }

    quickActionBtn.let { btn ->
        val status = pkgState.status()
        val action: Pair<Int, () -> Unit>? = when (status) {
            PackageState.Status.NOT_INSTALLED ->
                R.string.btn_install to {
                    startPackageInstallFromUi(rPackage, isUpdate = false, fragment)
                }
            PackageState.Status.OUT_OF_DATE ->
                R.string.btn_update to {
                    startPackageInstallFromUi(rPackage, isUpdate = true, fragment)
                }
            PackageState.Status.UP_TO_DATE -> {
                val launchIntent = pkgManager.getLaunchIntentForPackage(pkgState.pkgName)
                if (launchIntent != null && pkgState.pkgName != app.grapheneos.apps.core.selfPkgName) {
                    R.string.btn_open to { fragment.startActivity(launchIntent) }
                } else null
            }
            else -> null
        }
        btn.isGone = action == null || fragment is UpdatesScreen && status == PackageState.Status.UP_TO_DATE
        if (action != null) {
            btn.setText(action.first)
            btn.contentDescription = "${rPackage.label}: ${fragment.getString(action.first)}"
            btn.setOnClickListener { action.second() }
        }
    }

    root.contentDescription = listOf(
        rPackage.label,
        publisher.text,
        status.text,
    ).filterNotNull().joinToString(", ")
    root.tag = pkgState
}

fun PackageListItemBinding.setOnClickListener(fragment: Fragment) {
    root.setOnClickListener { root ->
        val packageState = root.tag as PackageState
        val pkgName = packageState.pkgName
        fragment.findNavController().navigate(NavGraphDirections.actionToDetailsScreen(pkgName))
    }
}
