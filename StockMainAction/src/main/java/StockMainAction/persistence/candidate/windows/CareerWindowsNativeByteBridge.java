package StockMainAction.persistence.candidate.windows;

import StockMainAction.persistence.candidate.windows.CareerWindowsByteBackendCandidate.Outcome;
import StockMainAction.persistence.candidate.windows.CareerWindowsByteBackendCandidate.Result;
import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.WinBase;
import com.sun.jna.platform.win32.WinDef.DWORD;
import com.sun.jna.platform.win32.WinNT.HANDLEByReference;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.ptr.IntByReference;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Native calls are reached only from the explicit scratch-only preflight. */
public final class CareerWindowsNativeByteBridge {
    private static final int DRIVE_FIXED = 3;
    private static final int FILE_LIST_DIRECTORY = 0x0001;
    private static final int FILE_WRITE_DATA = 0x0002;
    private static final int FILE_READ_ATTRIBUTES = 0x0080;
    private static final int FILE_TRAVERSE = 0x0020;
    private static final int DELETE = 0x00010000;
    private static final int SYNCHRONIZE = 0x00100000;
    private static final int FILE_SHARE_READ = 0x0001;
    private static final int FILE_SHARE_WRITE = 0x0002;
    private static final int FILE_SHARE_DELETE = 0x0004;
    private static final int FILE_CREATE = 0x00000002;
    private static final int FILE_OPEN = 0x00000001;
    private static final int FILE_DIRECTORY_FILE = 0x00000001;
    private static final int FILE_NON_DIRECTORY_FILE = 0x00000040;
    private static final int FILE_SYNCHRONOUS_IO_NONALERT = 0x00000020;
    private static final int FILE_OPEN_REPARSE_POINT = 0x00200000;
    private static final int FILE_ATTRIBUTE_DIRECTORY = 0x00000010;
    private static final int FILE_ATTRIBUTE_TEMPORARY = 0x00000100;
    private static final int OBJ_CASE_INSENSITIVE = 0x00000040;
    private static final int FILE_RENAME_INFO = 3;
    private static final int FILE_DISPOSITION_INFO = 4;

    private CareerWindowsNativeByteBridge() {
    }

    static Result replaceScratchTarget(Path workspaceRoot, byte[] encodedBytes) {
        List<WinNT.HANDLE> pathHandles = new ArrayList<>();
        try {
            Kernel32 kernel = NativeAccess.kernel32();
            Path root = workspaceRoot.getRoot();
            if (root == null || root.toString().startsWith("\\\\")
                    || kernel.GetDriveType(root.toString()) != DRIVE_FIXED) {
                return notReplaced("LOCAL_FIXED_VOLUME_REQUIRED");
            }
            if (!holdAndCheckPath(kernel, workspaceRoot, pathHandles)) {
                return notReplaced("WORKSPACE_PATH_IDENTITY_REJECTED");
            }

            WinNT.HANDLE workspaceHandle = pathHandles.get(pathHandles.size() - 1);
            return createAndReplaceScratchTarget(kernel, workspaceHandle, encodedBytes);
        } catch (Throwable failure) {
            rethrowFatal(failure);
            return notReplaced("NATIVE_PREFLIGHT_FAILED");
        } finally {
            for (int index = pathHandles.size() - 1; index >= 0; index--) {
                closeQuietly(pathHandles.get(index));
            }
        }
    }

    private static boolean holdAndCheckPath(Kernel32 kernel,
            Path workspaceRoot,
            List<WinNT.HANDLE> heldHandles) {
        // These observations are diagnostic only. Path-based component opens do
        // not prove parent-child binding across concurrent namespace changes.
        Path current = workspaceRoot.getRoot();
        if (current == null) {
            return false;
        }
        WinNT.HANDLE rootHandle = openVolumeRoot(current.toString());
        if (isInvalid(rootHandle)) {
            return false;
        }
        heldHandles.add(rootHandle);
        FileIdentity rootIdentity = identity(kernel, rootHandle);
        if (rootIdentity == null || rootIdentity.reparsePoint || !rootIdentity.directory) {
            return false;
        }

        List<FileIdentity> seenIdentities = new ArrayList<>();
        seenIdentities.add(rootIdentity);
        for (Path component : workspaceRoot) {
            String componentName = component.toString();
            if (!isSingleSafeComponent(componentName)) {
                return false;
            }
            WinNT.HANDLE parent = heldHandles.get(heldHandles.size() - 1);
            WinNT.HANDLE handle = openDirectoryRelative(parent, componentName);
            if (isInvalid(handle)) {
                return false;
            }
            heldHandles.add(handle);
            FileIdentity currentIdentity = identity(kernel, handle);
            if (currentIdentity == null || currentIdentity.reparsePoint || !currentIdentity.directory
                    || currentIdentity.volumeSerial != rootIdentity.volumeSerial
                    || seenIdentities.stream().anyMatch(currentIdentity::sameObject)) {
                return false;
            }
            seenIdentities.add(currentIdentity);
        }
        return true;
    }

    private static WinNT.HANDLE openVolumeRoot(String win32Root) {
        if (win32Root == null || win32Root.length() != 3
                || !Character.isLetter(win32Root.charAt(0))
                || win32Root.charAt(1) != ':' || win32Root.charAt(2) != '\\') {
            return WinBase.INVALID_HANDLE_VALUE;
        }
        // NtCreateFile accepts a fully qualified NT object name when RootDirectory is NULL.
        String ntRoot = "\\??\\" + win32Root;
        return ntCreate(null, ntRoot,
                FILE_LIST_DIRECTORY | FILE_READ_ATTRIBUTES | SYNCHRONIZE,
                FILE_SHARE_READ | FILE_SHARE_WRITE,
                FILE_OPEN,
                FILE_OPEN_REPARSE_POINT | FILE_SYNCHRONOUS_IO_NONALERT,
                0);
    }

    private static boolean isSingleSafeComponent(String component) {
        return component != null && !component.isBlank()
                && !".".equals(component) && !"..".equals(component)
                && component.indexOf('\\') < 0 && component.indexOf('/') < 0
                && component.indexOf(':') < 0;
    }

    private static WinNT.HANDLE openDirectoryRelative(WinNT.HANDLE parent, String component) {
        return ntCreateRelative(parent, component,
                FILE_LIST_DIRECTORY | FILE_READ_ATTRIBUTES | SYNCHRONIZE,
                FILE_SHARE_READ | FILE_SHARE_WRITE,
                FILE_OPEN,
                FILE_OPEN_REPARSE_POINT | FILE_SYNCHRONOUS_IO_NONALERT,
                0);
    }

    private static Result createAndReplaceScratchTarget(Kernel32 kernel,
            WinNT.HANDLE workspaceHandle,
            byte[] payload) {
        String directoryName = "codex-e3c3-" + UUID.randomUUID().toString().replace("-", "");
        WinNT.HANDLE scratchDirectory = null;
        WinNT.HANDLE target = null;
        WinNT.HANDLE source = null;
        FileIdentity scratchIdentity = null;
        FileIdentity workspaceIdentity = null;
        FileIdentity targetIdentity = null;
        FileIdentity sourceIdentity = null;
        String resultCode = "SCRATCH_REPLACEMENT_PREFLIGHT_FAILED";
        boolean scratchIdentityVerified = false;
        boolean targetCreateAttempted = false;
        boolean targetIdentityVerified = false;
        boolean targetDispositionSet = false;
        boolean targetRemoved = false;
        boolean sourceCreateAttempted = false;
        boolean sourceIdentityVerified = false;
        boolean sourceDispositionSet = false;
        boolean sourceRemoved = false;
        boolean renameAttempted = false;
        try {
            scratchDirectory = ntCreateRelative(workspaceHandle, directoryName,
                    FILE_LIST_DIRECTORY | FILE_TRAVERSE | FILE_READ_ATTRIBUTES
                            | DELETE | SYNCHRONIZE,
                    FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE,
                    FILE_CREATE,
                    FILE_DIRECTORY_FILE | FILE_SYNCHRONOUS_IO_NONALERT,
                    FILE_ATTRIBUTE_DIRECTORY);
            if (isInvalid(scratchDirectory)) {
                resultCode = "SCRATCH_DIRECTORY_CREATE_REJECTED";
            } else {
                scratchIdentity = identity(kernel, scratchDirectory);
                workspaceIdentity = identity(kernel, workspaceHandle);
                if (scratchIdentity == null || workspaceIdentity == null
                        || !scratchIdentity.directory || scratchIdentity.reparsePoint
                        || scratchIdentity.volumeSerial != workspaceIdentity.volumeSerial) {
                    resultCode = "SCRATCH_DIRECTORY_IDENTITY_REJECTED";
                } else {
                    scratchIdentityVerified = true;
                    byte[] targetSeed = "E3C3 scratch target seed\n"
                            .getBytes(StandardCharsets.UTF_8);
                    targetCreateAttempted = true;
                    target = ntCreateRelative(scratchDirectory, "target.bin",
                            FILE_WRITE_DATA | FILE_READ_ATTRIBUTES | DELETE | SYNCHRONIZE,
                            FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE,
                            FILE_CREATE,
                            FILE_NON_DIRECTORY_FILE | FILE_SYNCHRONOUS_IO_NONALERT,
                            FILE_ATTRIBUTE_TEMPORARY);
                    if (isInvalid(target)) {
                        resultCode = "TARGET_CREATE_NEW_REJECTED";
                    } else {
                        targetIdentity = identity(kernel, target);
                        if (targetIdentity == null || targetIdentity.directory
                                || targetIdentity.reparsePoint
                                || targetIdentity.volumeSerial != workspaceIdentity.volumeSerial) {
                            resultCode = "TARGET_IDENTITY_REJECTED";
                        } else {
                            targetIdentityVerified = true;
                            IntByReference targetWritten = new IntByReference();
                            if (!kernel.WriteFile(target, targetSeed, targetSeed.length,
                                    targetWritten, null)
                                    || targetWritten.getValue() != targetSeed.length) {
                                resultCode = "TARGET_WRITE_FAILED";
                            } else if (!kernel.FlushFileBuffers(target)) {
                                resultCode = "TARGET_FLUSH_FAILED";
                            } else {
                                sourceCreateAttempted = true;
                                source = ntCreateRelative(scratchDirectory, "source.bin",
                                        FILE_WRITE_DATA | FILE_READ_ATTRIBUTES | DELETE | SYNCHRONIZE,
                                        0,
                                        FILE_CREATE,
                                        FILE_NON_DIRECTORY_FILE
                                                | FILE_SYNCHRONOUS_IO_NONALERT,
                                        FILE_ATTRIBUTE_TEMPORARY);
                                if (isInvalid(source)) {
                                    resultCode = "SOURCE_CREATE_NEW_REJECTED";
                                } else {
                                    sourceIdentity = identity(kernel, source);
                                    if (sourceIdentity == null || sourceIdentity.directory
                                            || sourceIdentity.reparsePoint
                                            || sourceIdentity.volumeSerial
                                                    != workspaceIdentity.volumeSerial) {
                                        resultCode = "SOURCE_IDENTITY_REJECTED";
                                    } else {
                                        sourceIdentityVerified = true;
                                        IntByReference written = new IntByReference();
                                        if (!kernel.WriteFile(source, payload, payload.length,
                                                written, null)
                                                || written.getValue() != payload.length) {
                                            resultCode = "SOURCE_WRITE_FAILED";
                                        } else if (!kernel.FlushFileBuffers(source)) {
                                            resultCode = "SOURCE_FLUSH_FAILED";
                                        } else if (!renameInputsStillMatch(kernel, workspaceHandle,
                                                workspaceIdentity, scratchDirectory,
                                                scratchIdentity, target, targetIdentity,
                                                source, sourceIdentity)) {
                                            resultCode = "RENAME_IDENTITY_PREFLIGHT_REJECTED";
                                        } else {
                                            FileRenameInformation renameInformation =
                                                    new FileRenameInformation(
                                                            scratchDirectory, "target.bin");
                                            if (!renameInformation.hasSupportedLayout()) {
                                                resultCode = "RENAME_INFO_LAYOUT_REJECTED";
                                            } else {
                                                renameInformation.write();
                                                renameAttempted = true;
                                                boolean renameReturned =
                                                        kernel.SetFileInformationByHandle(source,
                                                                FILE_RENAME_INFO,
                                                                renameInformation.getPointer(),
                                                                new DWORD(renameInformation.size()));
                                                resultCode = renameReturned
                                                        ? "RENAME_RETURNED_TRUE_COMMIT_UNKNOWN"
                                                        : "RENAME_RETURNED_FALSE_COMMIT_UNKNOWN";
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable failure) {
            rethrowFatal(failure);
            resultCode = renameAttempted
                    ? "RENAME_CALL_EXCEPTION_COMMIT_UNKNOWN"
                    : "SCRATCH_REPLACEMENT_PREFLIGHT_FAILED";
        } finally {
            if (!renameAttempted && target != null && !isInvalid(target)) {
                if (targetIdentityVerified) {
                    try {
                        FileIdentity currentTargetIdentity = identity(kernel, target);
                        boolean targetIdentityStillMatches = targetIdentity != null
                                && targetIdentity.sameObject(currentTargetIdentity)
                                && currentTargetIdentity != null
                                && !currentTargetIdentity.directory
                                && !currentTargetIdentity.reparsePoint
                                && workspaceIdentity != null
                                && currentTargetIdentity.volumeSerial
                                        == workspaceIdentity.volumeSerial;
                        if (targetIdentityStillMatches) {
                            targetDispositionSet = markDeleteDisposition(kernel, target);
                        }
                        if (!targetDispositionSet) {
                            resultCode = targetIdentityStillMatches
                                    ? "TARGET_DISPOSITION_FAILED"
                                    : "TARGET_CLEANUP_IDENTITY_MISMATCH";
                        }
                    } catch (Throwable cleanupFailure) {
                        rethrowFatal(cleanupFailure);
                        resultCode = "TARGET_DISPOSITION_FAILED";
                    }
                }
            }
            if (!renameAttempted && source != null && !isInvalid(source)) {
                if (sourceIdentityVerified) {
                    try {
                        FileIdentity currentSourceIdentity = identity(kernel, source);
                        boolean sourceIdentityStillMatches = sourceIdentity != null
                                && sourceIdentity.sameObject(currentSourceIdentity)
                                && currentSourceIdentity != null
                                && !currentSourceIdentity.directory
                                && !currentSourceIdentity.reparsePoint
                                && workspaceIdentity != null
                                && currentSourceIdentity.volumeSerial == workspaceIdentity.volumeSerial;
                        if (sourceIdentityStillMatches) {
                            sourceDispositionSet = markDeleteDisposition(kernel, source);
                        }
                        if (!sourceDispositionSet) {
                            resultCode = sourceIdentityStillMatches
                                    ? "SOURCE_DISPOSITION_FAILED"
                                    : "SOURCE_CLEANUP_IDENTITY_MISMATCH";
                        }
                    } catch (Throwable cleanupFailure) {
                        rethrowFatal(cleanupFailure);
                        resultCode = "SOURCE_DISPOSITION_FAILED";
                    }
                }
            }

            if (target != null && !isInvalid(target)) {
                try {
                    boolean targetClosed = kernel.CloseHandle(target);
                    targetRemoved = targetClosed && targetDispositionSet;
                    if (!targetClosed && !renameAttempted) {
                        resultCode = "TARGET_CLOSE_FAILED";
                    }
                } catch (Throwable closeFailure) {
                    rethrowFatal(closeFailure);
                    if (!renameAttempted) resultCode = "TARGET_CLOSE_FAILED";
                }
            }
            if (source != null && !isInvalid(source)) {
                try {
                    boolean sourceClosed = kernel.CloseHandle(source);
                    sourceRemoved = sourceClosed && sourceDispositionSet;
                    if (!sourceClosed && !renameAttempted) {
                        resultCode = "SOURCE_CLOSE_FAILED";
                    }
                } catch (Throwable closeFailure) {
                    rethrowFatal(closeFailure);
                    if (!renameAttempted) resultCode = "SOURCE_CLOSE_FAILED";
                }
            }

            try {
                boolean safeToDeleteDirectory = !renameAttempted && scratchIdentityVerified
                        && (!targetCreateAttempted || targetRemoved)
                        && (!sourceCreateAttempted || sourceRemoved);
                if (scratchDirectory != null && !isInvalid(scratchDirectory)
                        && safeToDeleteDirectory) {
                    FileIdentity currentScratchIdentity = identity(kernel, scratchDirectory);
                    boolean scratchIdentityStillMatches = scratchIdentity != null
                            && scratchIdentity.sameObject(currentScratchIdentity)
                            && currentScratchIdentity != null
                            && currentScratchIdentity.directory
                            && !currentScratchIdentity.reparsePoint
                            && workspaceIdentity != null
                            && currentScratchIdentity.volumeSerial == workspaceIdentity.volumeSerial;
                    if (!scratchIdentityStillMatches) {
                        resultCode = "SCRATCH_DIRECTORY_CLEANUP_IDENTITY_MISMATCH";
                    } else if (!markDeleteDisposition(kernel, scratchDirectory)) {
                        resultCode = "SCRATCH_DIRECTORY_CLEANUP_FAILED";
                    }
                }
            } catch (Throwable cleanupFailure) {
                rethrowFatal(cleanupFailure);
                if (!renameAttempted) resultCode = "SCRATCH_DIRECTORY_CLEANUP_FAILED";
            } finally {
                try {
                    if (scratchDirectory != null && !isInvalid(scratchDirectory)
                            && !kernel.CloseHandle(scratchDirectory)) {
                        if (!renameAttempted) resultCode = "SCRATCH_DIRECTORY_CLOSE_FAILED";
                    }
                } catch (Throwable closeFailure) {
                    rethrowFatal(closeFailure);
                    if (!renameAttempted) resultCode = "SCRATCH_DIRECTORY_CLOSE_FAILED";
                }
            }
        }
        return renameAttempted
                ? new Result(Outcome.COMMIT_UNKNOWN, resultCode)
                : notReplaced(resultCode);
    }

    private static boolean markDeleteDisposition(Kernel32 kernel, WinNT.HANDLE handle) {
        Memory disposition = new Memory(1);
        disposition.setByte(0, (byte) 1);
        return kernel.SetFileInformationByHandle(handle,
                FILE_DISPOSITION_INFO, disposition, new DWORD(1));
    }

    private static boolean renameInputsStillMatch(Kernel32 kernel,
            WinNT.HANDLE workspaceHandle, FileIdentity workspaceIdentity,
            WinNT.HANDLE scratchDirectory, FileIdentity scratchIdentity,
            WinNT.HANDLE target, FileIdentity targetIdentity,
            WinNT.HANDLE source, FileIdentity sourceIdentity) {
        FileIdentity currentWorkspace = identity(kernel, workspaceHandle);
        FileIdentity currentScratch = identity(kernel, scratchDirectory);
        FileIdentity currentTarget = identity(kernel, target);
        FileIdentity currentSource = identity(kernel, source);
        return workspaceIdentity != null && workspaceIdentity.sameObject(currentWorkspace)
                && currentWorkspace != null && currentWorkspace.directory
                && !currentWorkspace.reparsePoint
                && scratchIdentity != null && scratchIdentity.sameObject(currentScratch)
                && currentScratch != null && currentScratch.directory
                && !currentScratch.reparsePoint
                && currentScratch.volumeSerial == currentWorkspace.volumeSerial
                && targetIdentity != null && targetIdentity.sameObject(currentTarget)
                && currentTarget != null && !currentTarget.directory
                && !currentTarget.reparsePoint
                && currentTarget.volumeSerial == currentWorkspace.volumeSerial
                && sourceIdentity != null && sourceIdentity.sameObject(currentSource)
                && currentSource != null && !currentSource.directory
                && !currentSource.reparsePoint
                && currentSource.volumeSerial == currentWorkspace.volumeSerial
                && !currentSource.sameObject(currentTarget);
    }

    private static void rethrowFatal(Throwable failure) {
        if (failure instanceof VirtualMachineError fatal) throw fatal;
        if (failure instanceof ThreadDeath fatal) throw fatal;
    }

    private static WinNT.HANDLE ntCreateRelative(WinNT.HANDLE parent,
            String name,
            int desiredAccess,
            int shareAccess,
            int disposition,
            int createOptions,
            int fileAttributes) {
        if (parent == null || isInvalid(parent) || !isSingleSafeComponent(name)) {
            return WinBase.INVALID_HANDLE_VALUE;
        }
        return ntCreate(parent, name, desiredAccess, shareAccess,
                disposition, createOptions, fileAttributes);
    }

    private static WinNT.HANDLE ntCreate(WinNT.HANDLE parent,
            String name,
            int desiredAccess,
            int shareAccess,
            int disposition,
            int createOptions,
            int fileAttributes) {
        if (name == null || (parent == null && !name.startsWith("\\??\\"))) {
            return WinBase.INVALID_HANDLE_VALUE;
        }

        Memory nameBuffer = new Memory((long) (name.length() + 1) * Native.WCHAR_SIZE);
        nameBuffer.setWideString(0, name);
        UnicodeString unicodeName = new UnicodeString();
        unicodeName.Length = (short) (name.length() * Native.WCHAR_SIZE);
        unicodeName.MaximumLength = (short) ((name.length() + 1) * Native.WCHAR_SIZE);
        unicodeName.Buffer = nameBuffer;
        unicodeName.write();

        ObjectAttributes objectAttributes = new ObjectAttributes();
        objectAttributes.RootDirectory = parent;
        objectAttributes.ObjectName = unicodeName.getPointer();
        objectAttributes.Attributes = OBJ_CASE_INSENSITIVE;
        objectAttributes.Length = objectAttributes.size();
        objectAttributes.write();

        IoStatusBlock ioStatus = new IoStatusBlock();
        ioStatus.clear();
        ioStatus.write();
        HANDLEByReference handle = new HANDLEByReference();
        int status = NativeAccess.ntdll().NtCreateFile(handle.getPointer(),
                desiredAccess, objectAttributes.getPointer(), ioStatus.getPointer(),
                null, fileAttributes, shareAccess, disposition, createOptions, null, 0);
        WinNT.HANDLE value = handle.getValue();
        if (status < 0 || isInvalid(value)) {
            if (value != null && !isInvalid(value)) {
                NativeAccess.kernel32().CloseHandle(value);
            }
            return WinBase.INVALID_HANDLE_VALUE;
        }
        return value;
    }

    private static FileIdentity identity(Kernel32 kernel, WinNT.HANDLE handle) {
        WinBase.FILE_ID_INFO fileId = new WinBase.FILE_ID_INFO();
        if (!kernel.GetFileInformationByHandleEx(handle, WinBase.FileIdInfo,
                fileId.getPointer(), new DWORD(fileId.size()))) {
            return null;
        }
        fileId.read();

        WinBase.FILE_BASIC_INFO basic = new WinBase.FILE_BASIC_INFO();
        if (!kernel.GetFileInformationByHandleEx(handle, WinBase.FileBasicInfo,
                basic.getPointer(), new DWORD(basic.size()))) {
            return null;
        }
        basic.read();

        byte[] identifier = new byte[16];
        for (int index = 0; index < identifier.length; index++) {
            identifier[index] = fileId.FileId.Identifier[index].byteValue();
        }
        int attributes = basic.FileAttributes;
        return new FileIdentity(fileId.VolumeSerialNumber,
                identifier,
                (attributes & WinNT.FILE_ATTRIBUTE_REPARSE_POINT) != 0,
                (attributes & WinNT.FILE_ATTRIBUTE_DIRECTORY) != 0);
    }

    private static boolean isInvalid(WinNT.HANDLE handle) {
        if (handle == null || handle.getPointer() == null) {
            return true;
        }
        return Pointer.nativeValue(handle.getPointer())
                == Pointer.nativeValue(WinBase.INVALID_HANDLE_VALUE.getPointer());
    }

    private static void closeQuietly(WinNT.HANDLE handle) {
        if (handle != null && !isInvalid(handle)) {
            try {
                NativeAccess.kernel32().CloseHandle(handle);
            } catch (Throwable ignored) {
                // Closing preflight handles does not change the fail-closed result.
            }
        }
    }

    private static Result notReplaced(String code) {
        return new Result(Outcome.NOT_REPLACED, code);
    }

    private static final class NativeAccess {
        private NativeAccess() {
        }

        private static Kernel32 kernel32() {
            return Kernel32.INSTANCE;
        }

        private static NtDll ntdll() {
            return NtDll.INSTANCE;
        }
    }

    private interface NtDll extends com.sun.jna.win32.StdCallLibrary {
        NtDll INSTANCE = Native.load("ntdll", NtDll.class);

        int NtCreateFile(Pointer fileHandle,
                int desiredAccess,
                Pointer objectAttributes,
                Pointer ioStatusBlock,
                Pointer allocationSize,
                int fileAttributes,
                int shareAccess,
                int createDisposition,
                int createOptions,
                Pointer eaBuffer,
                int eaLength);
    }

    @Structure.FieldOrder({"Length", "MaximumLength", "Buffer"})
    public static final class UnicodeString extends Structure {
        public short Length;
        public short MaximumLength;
        public Pointer Buffer;

        public UnicodeString() {
        }
    }

    @Structure.FieldOrder({"Length", "RootDirectory", "ObjectName", "Attributes",
            "SecurityDescriptor", "SecurityQualityOfService"})
    public static final class ObjectAttributes extends Structure {
        public int Length;
        public WinNT.HANDLE RootDirectory;
        public Pointer ObjectName;
        public int Attributes;
        public Pointer SecurityDescriptor;
        public Pointer SecurityQualityOfService;

        public ObjectAttributes() {
        }
    }

    @Structure.FieldOrder({"Status", "Information"})
    public static final class IoStatusBlock extends Structure {
        public Pointer Status;
        public Pointer Information;

        public IoStatusBlock() {
        }
    }

    @Structure.FieldOrder({"replaceIfExistsUnion", "rootDirectory", "fileNameLength", "fileName"})
    public static final class FileRenameInformation extends Structure {
        public int replaceIfExistsUnion;
        public WinNT.HANDLE rootDirectory;
        public int fileNameLength;
        public byte[] fileName;

        public FileRenameInformation(WinNT.HANDLE rootDirectory, String simpleName) {
            if (rootDirectory == null || isInvalid(rootDirectory)
                    || !isSingleSafeComponent(simpleName)
                    || Native.WCHAR_SIZE != Short.BYTES) {
                throw new IllegalArgumentException("A handle-bound rename target is required");
            }
            byte[] name = simpleName.getBytes(StandardCharsets.UTF_16LE);
            this.fileName = java.util.Arrays.copyOf(name, name.length + Short.BYTES);
            this.replaceIfExistsUnion = 1;
            this.rootDirectory = rootDirectory;
            this.fileNameLength = name.length;
        }

        public boolean hasSupportedLayout() {
            int expectedRootDirectoryOffset = alignTo(Integer.BYTES, Native.POINTER_SIZE);
            int expectedFileNameLengthOffset = expectedRootDirectoryOffset + Native.POINTER_SIZE;
            int expectedFileNameOffset = expectedFileNameLengthOffset + Integer.BYTES;
            return fieldOffset("replaceIfExistsUnion") == 0
                    && fieldOffset("rootDirectory") == expectedRootDirectoryOffset
                    && fieldOffset("fileNameLength") == expectedFileNameLengthOffset
                    && fieldOffset("fileName") == expectedFileNameOffset
                    && size() >= expectedFileNameOffset + fileName.length;
        }

        private static int alignTo(int value, int alignment) {
            return (value + alignment - 1) & -alignment;
        }
    }

    private static final class FileIdentity {
        private final long volumeSerial;
        private final byte[] fileId;
        private final boolean reparsePoint;
        private final boolean directory;

        private FileIdentity(long volumeSerial,
                byte[] fileId,
                boolean reparsePoint,
                boolean directory) {
            this.volumeSerial = volumeSerial;
            this.fileId = fileId;
            this.reparsePoint = reparsePoint;
            this.directory = directory;
        }

        private boolean sameObject(FileIdentity other) {
            return other != null
                    && volumeSerial == other.volumeSerial
                    && java.util.Arrays.equals(fileId, other.fileId);
        }
    }
}
