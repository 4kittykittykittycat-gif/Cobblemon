package net.fabricmc.fabric.impl.resource.loader;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.resource.ModResourcePack;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.lax1dude.eaglercraft.v1_8.minecraft.EaglerHosted;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.AssetMapPack;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.IoSupplier;

/** Fabric's pack of a mod's files. Here a mod's files are "mod-cobblemon/assets/..." in the page's list, not folders on a disk. */
public class ModNioResourcePack implements PackResources, ModResourcePack {
	private final String id;
	private final ModMetadata info;
	private final PackType type;
	private final ResourcePackActivationType activation;
	private final AssetMapPack files;
	private final Map<PackType, Set<String>> namespaces;

	public static ModNioResourcePack create(String id, ModContainer mod, String subPath, PackType type, ResourcePackActivationType activation) {
		String root = "mod-" + mod.getMetadata().getId() + "/" + (subPath == null ? "" : subPath + "/");
		Map<PackType, Set<String>> names = new EnumMap<>(PackType.class);
		Map<String, byte[]> all = EaglerHosted.webAssetMapSupplier.get();
		for (PackType t : PackType.values()) {
			Set<String> s = new TreeSet<>();
			String start = root + t.getDirectory() + "/";
			for (String f : all.keySet()) {
				if (f.startsWith(start)) {
					int e = f.indexOf('/', start.length());
					if (e > 0) {
						s.add(f.substring(start.length(), e));
					}
				}
			}
			names.put(t, s);
		}
		return names.get(type).isEmpty() ? null : new ModNioResourcePack(id, mod.getMetadata(), root, all, type, activation, names);
	}

	private ModNioResourcePack(String id, ModMetadata info, String root, Map<String, byte[]> all, PackType type, ResourcePackActivationType activation, Map<PackType, Set<String>> names) {
		this.id = id;
		this.info = info;
		this.type = type;
		this.activation = activation;
		this.namespaces = names;
		this.files = new AssetMapPack(null, Set.of(), all, root, id);
	}

	@Override
	public IoSupplier<InputStream> getRootResource(String... path) {
		IoSupplier<InputStream> f = this.files.getRootResource(path);
		String name = String.join("/", path);
		return f != null || !ModResourcePackUtil.containsDefault(this.info, name) ? f : () -> ModResourcePackUtil.openDefault(this.info, this.type, name);
	}

	@Override
	public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
		return this.files.getResource(type, id);
	}

	@Override
	public void listResources(PackType type, String namespace, String path, ResourceOutput out) {
		this.files.listResources(type, namespace, path, out);
	}

	@Override
	public Set<String> getNamespaces(PackType type) {
		return this.namespaces.get(type);
	}

	@Override
	public <T> T getMetadataSection(MetadataSectionSerializer<T> reader) throws IOException {
		try (InputStream in = this.getRootResource("pack.mcmeta").get()) {
			return AbstractPackResources.getMetadataFromStream(reader, in);
		}
	}

	@Override
	public void close() {
	}

	@Override
	public ModMetadata getFabricModMetadata() {
		return this.info;
	}

	public ResourcePackActivationType getActivationType() {
		return this.activation;
	}

	@Override
	public String packId() {
		return this.id;
	}
}
