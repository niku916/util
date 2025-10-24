package nic.dms;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.faces.application.FacesMessage;
import javax.ws.rs.client.Client;
import javax.ws.rs.client.ClientBuilder;
import javax.ws.rs.client.Entity;
import javax.ws.rs.client.WebTarget;
import javax.ws.rs.core.MediaType;

import org.apache.commons.codec.binary.Base64;
import nic.org.apache.log4j.Logger;
import nic.vahan.form.impl.dmsFileImpl;

import org.codehaus.jackson.map.ObjectMapper;
import org.json.JSONArray;
import org.json.JSONObject;
import org.primefaces.context.RequestContext;

import com.google.gson.Gson;
import com.itextpdf.text.Document;
import com.itextpdf.text.Image;
import com.itextpdf.text.pdf.PdfWriter;

import nic.dms.common.constant.CommonConstant;
import nic.dms.common.utils.CommonUtils;
import nic.dms.common.utils.JSFUtils;
import nic.dms.pojo.DmsDocument;
import nic.dms.pojo.DmsDocumentUpload;
import nic.dms.pojo.DmsFileDetail;
import nic.dms.pojo.DmsFileUploadDetail;
import nic.dms.pojo.DmsUpload;
import nic.dms.pojo.DocumentDetail;
import nic.dms.pojo.OnlineUploadDoc;
import nic.dms.pojo.SubcategoryMasterData;
import nic.dms.pojo.reqestresponse.DmsEsignDetailsUpdateRequest;
import nic.dms.pojo.reqestresponse.DmsRequest;
import nic.dms.pojo.reqestresponse.DoublesignPendingRecords;
import nic.dms.pojo.reqestresponse.ServiceResponse;

public class DmsUploadUtil {
	private static final Logger LOGGER = Logger.getLogger(DmsUploadUtil.class);

	// upload documents==========================
	// upload file in case of merge == iterate loop to upload the same file
	// corresponding to each dms file
	public void uploadMergeDocumentToDms(DmsDocumentUpload dmsDocumentUpload, Integer index, String uploadedFrom) {
		try {
			String fileName = dmsDocumentUpload.getMergefileName();
			List<DocumentDetail> documents = dmsDocumentUpload.getDmsDocument().getDocumentList();
			int cnt = 0;
			for (DocumentDetail document : documents) {
				if (document.getDmsUpload().getFileSelect()) {
					uploadDocument(dmsDocumentUpload, cnt, uploadedFrom, fileName);
					document.getDmsUpload().setFileSelect(false);
					document.getDmsUpload().setEsigned(true);
					document.setSelectOrder(2);
				}
				cnt++;
			}
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
	}

	// upload without merge file ================================
	public boolean uploadDocumentToDms(DmsDocumentUpload dmsDocumentUpload, Integer index, String uploadedFrom) {
		boolean status = false;
		try {
			String fileName = dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload()
					.getFileName();
			status = uploadDocument(dmsDocumentUpload, index, uploadedFrom, fileName);
			return status;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return status;
	}

	public boolean uploadDocument(DmsDocumentUpload dmsDocumentUpload, Integer index, String uploadedFrom,
			String fileName) {
		boolean status = false;
		try {
			DmsFileUploadDetail dmsFileUploadDetail = new DmsFileUploadDetail();
			DmsFileDetail dmsFileDetail = new DmsFileDetail();
			DocumentDetail document = dmsDocumentUpload.getDmsDocument().getDocumentList().get(index);

			dmsFileDetail.setFileName(fileName);

			File file = new File(CommonConstant.FILE_PATH + fileName);
			byte[] fileContent = Files.readAllBytes(file.toPath());
			dmsFileDetail.setApiFile(fileContent);
			dmsFileDetail.setDocCatgId(document.getCatId());
			dmsFileDetail.setUploaded(false);
			dmsFileDetail.setDocId(document.getSubcategoryMasterData().getSubCatId());

			List<DmsFileDetail> dmsFileDetails = new ArrayList<DmsFileDetail>();
			dmsFileDetails.add(dmsFileDetail);
			dmsFileUploadDetail.setDmsFileDetails(dmsFileDetails);

			dmsFileUploadDetail.setJKey(CommonConstant.J_KEY);
			dmsFileUploadDetail.setJSecurityKey(CommonConstant.J_SECURITY_KEY);
			dmsFileUploadDetail.setState(dmsDocumentUpload.getDmsDocument().getState());
			dmsFileUploadDetail.setApplno(dmsDocumentUpload.getDmsDocument().getApplno());
			boolean uploadStatus = false;
			String key = getKey(dmsFileUploadDetail, document,
					dmsDocumentUpload.getDmsRequest().getDmsServiceUrl() + CommonConstant.DOC_KEY + "/");

			ServiceResponse sres = uploadDmsDocument(dmsFileUploadDetail, dmsDocumentUpload, document, key,
					uploadedFrom);

			if (sres != null) {
				if (CommonConstant.DMS_UPLOAD_SUCCESS.equalsIgnoreCase(sres.getStatusValue())) {
					document.getDmsUpload().setDmsUploaded(true);
					FacesMessage message = new FacesMessage(FacesMessage.SEVERITY_INFO, "",
							JSFUtils.getRelevantLangMsg("lebelname.uploadedSuccess"));
					RequestContext.getCurrentInstance().showMessageInDialog(message);
					// delete the local file
					String filePath = CommonConstant.FILE_PATH;
					Path path = new File(filePath, document.getDmsUpload().getFileName()).toPath();
					Files.deleteIfExists(path);
					status = true;
					dmsFileImpl.saveUpdateDmsUpdateDetail(dmsDocumentUpload, index, uploadedFrom);
				} else {
					document.getDmsUpload().setDmsUploaded(false);
					FacesMessage message = new FacesMessage(FacesMessage.SEVERITY_ERROR, "", sres.getMessage());
					RequestContext.getCurrentInstance().showMessageInDialog(message);
				}
			} else {
				document.getDmsUpload().setDmsUploaded(false);
				FacesMessage message = new FacesMessage(FacesMessage.SEVERITY_ERROR, "",
						JSFUtils.getRelevantLangMsg("lebelname.esign.dmsNotConnect"));
				RequestContext.getCurrentInstance().showMessageInDialog(message);
			}

			return status;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return status;
	}

	// update documents ============================================
	// update file in case of merge == iterate loop to upload the same file
	// corresponding to each dms file
	public void updateMergeDocumentToDms(DmsDocumentUpload dmsDocumentUpload, Integer index, String uploadedFrom) {
		try {
			String fileName = dmsDocumentUpload.getMergefileName();
			List<DocumentDetail> documents = dmsDocumentUpload.getDmsDocument().getDocumentList();
			int cnt = 0;
			for (DocumentDetail document : documents) {
				if (document.getDmsUpload().getFileSelect()) {
					updateDocument(dmsDocumentUpload, cnt, uploadedFrom, fileName);
					document.getDmsUpload().setFileSelect(false);
					document.getDmsUpload().setEsigned(true);
					document.setSelectOrder(2);
				}
				cnt++;
			}
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
	}

	// update file without merge
	public boolean updateDocumentToDms(DmsDocumentUpload dmsDocumentUpload, Integer index, String uploadedFrom) {
		boolean status = false;
		try {
			String fileName = dmsDocumentUpload.getDmsDocument().getDocumentList().get(index).getDmsUpload()
					.getFileName();
			status = updateDocument(dmsDocumentUpload, index, uploadedFrom, fileName);
			return status;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return status;
	}

	public boolean updateDocument(DmsDocumentUpload dmsDocumentUpload, Integer index, String uploadedFrom,
			String fileName) {
		boolean status = false;
		try {
			DmsFileUploadDetail dmsFileUploadDetail = new DmsFileUploadDetail();
			DmsFileDetail dmsFileDetail = new DmsFileDetail();
			DocumentDetail document = dmsDocumentUpload.getDmsDocument().getDocumentList().get(index);

			dmsFileDetail.setFileName(fileName);

			File file = new File(CommonConstant.FILE_PATH + fileName);
			byte[] fileContent = Files.readAllBytes(file.toPath());
			dmsFileDetail.setApiFile(fileContent);

			dmsFileDetail.setDocCatgId(document.getCatId());
			dmsFileDetail.setUploaded(false);
			dmsFileDetail.setDocId(document.getSubcategoryMasterData().getSubCatId());

			List<DmsFileDetail> dmsFileDetails = new ArrayList<DmsFileDetail>();
			dmsFileDetails.add(dmsFileDetail);
			dmsFileUploadDetail.setDmsFileDetails(dmsFileDetails);

			dmsFileUploadDetail.setJKey(CommonConstant.J_KEY);
			dmsFileUploadDetail.setJSecurityKey(CommonConstant.J_SECURITY_KEY);
			dmsFileUploadDetail.setState(dmsDocumentUpload.getDmsDocument().getState());
			dmsFileUploadDetail.setApplno(dmsDocumentUpload.getDmsDocument().getApplno());

			String key = getKeyForUploadedFile(dmsDocumentUpload, document);
			if (!key.equals("")) {
				ServiceResponse sres = updateDmsDocument(dmsFileUploadDetail, dmsDocumentUpload, document, key,
						uploadedFrom);

				if (sres != null) {
					if (CommonConstant.DMS_UPLOAD_SUCCESS.equalsIgnoreCase(sres.getStatusValue())) {
						FacesMessage message = new FacesMessage(FacesMessage.SEVERITY_INFO, "",
								JSFUtils.getRelevantLangMsg("lebelname.uploadedSuccess"));
						RequestContext.getCurrentInstance().showMessageInDialog(message);

						String filePath = CommonConstant.FILE_PATH;
						Path path = new File(filePath, document.getDmsUpload().getFileName()).toPath();
						// Files.deleteIfExists(path);
						document.getDmsUpload().setDmsUploaded(true);
						status = true;
					} else {
						document.getDmsUpload().setDmsUploaded(false);
						FacesMessage message = new FacesMessage(FacesMessage.SEVERITY_ERROR, "", sres.getMessage());
						RequestContext.getCurrentInstance().showMessageInDialog(message);
					}
				} else {
					document.getDmsUpload().setDmsUploaded(false);
					FacesMessage message = new FacesMessage(FacesMessage.SEVERITY_ERROR, "",
							JSFUtils.getRelevantLangMsg("lebelname.esign.dmsNotConnect"));
					RequestContext.getCurrentInstance().showMessageInDialog(message);
				}
			}
			return status;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return status;
	}

	public ServiceResponse uploadDmsDocument(DmsFileUploadDetail dmsFileUploadDetail,
			DmsDocumentUpload dmsDocumentUpload, DocumentDetail documentDetail, String key, String uploadedFrom) {
		ServiceResponse sres = null;
		DmsRequest dmsRequest = dmsDocumentUpload.getDmsRequest();
		if (!key.equals("")) {
			dmsFileUploadDetail.setKey(key);
			dmsFileUploadDetail.setPrj_name("VCTZNS");
			sres = updateDocumentApiCall(dmsFileUploadDetail, dmsDocumentUpload.getDmsRequest());
			if (CommonConstant.DMS_UPLOAD_SUCCESS.equalsIgnoreCase(sres.getStatusValue())) {
				documentDetail.getDmsUpload().setKey(key);
				String docUrl = dmsRequest.getDmsServiceUrl() + CommonConstant.DOC_VIEW + "/" + key;
				documentDetail.getDmsUpload().setDocUrl(docUrl);
			}
		} else {
			sres = uploadDocumentApiCall(dmsFileUploadDetail, dmsDocumentUpload.getDmsRequest());
			if (CommonConstant.DMS_UPLOAD_SUCCESS.equalsIgnoreCase(sres.getStatusValue())) {
				key = getKeyForUploadedFile(dmsDocumentUpload, documentDetail);
				String docUrl = dmsRequest.getDmsServiceUrl() + CommonConstant.DOC_VIEW + "/" + key;
				documentDetail.getDmsUpload().setDocUrl(docUrl);
				documentDetail.getDmsUpload().setKey(key);

				if (dmsDocumentUpload.getDmsRequest().getEsignFlag()) {
					// service call from vahancitizen
					DmsEsignDetailsUpdateRequest updateRequest = prepareUpdateReqObj(dmsDocumentUpload, documentDetail,
							uploadedFrom);
					// TODO=============================
					String saveUrl = "";
					saveDmsEsignDetails(updateRequest, dmsDocumentUpload.getDmsRequest().getEsignDetailUpdateApi());
				}
			}
		}

		return sres;
	}

	// //update document
	public ServiceResponse updateDmsDocument(DmsFileUploadDetail dmsFileUploadDetail,
			DmsDocumentUpload dmsDocumentUpload, DocumentDetail documentDetail, String key, String uploadedFrom) {
		ServiceResponse sres = null;
		dmsFileUploadDetail.setKey(key);
		sres = updateDocumentApiCall(dmsFileUploadDetail, dmsDocumentUpload.getDmsRequest());
		if (CommonConstant.DMS_UPLOAD_SUCCESS.equalsIgnoreCase(sres.getStatusValue())) {
			documentDetail.getDmsUpload().setKey(key);
			String docUrl = dmsDocumentUpload.getDmsRequest().getDmsServiceUrl() + CommonConstant.DOC_VIEW + "/" + key;
			documentDetail.getDmsUpload().setDocUrl(docUrl);
			if (dmsDocumentUpload.getDmsRequest().getEsignFlag()) {
				// service call from vahancitizen
				DmsEsignDetailsUpdateRequest updateRequest = prepareUpdateReqObj(dmsDocumentUpload, documentDetail,
						uploadedFrom);
				// TODO=============================
				String saveUrl = "";
				saveDmsEsignDetails(updateRequest, dmsDocumentUpload.getDmsRequest().getEsignDetailUpdateApi());
			}

		}
		return sres;
	}

	// DMS Services++++++++++++++++++++++++++++++++++
	// ==================get list of document to be upload or already uploaded
	// ==============

	public DmsDocument getListofDocToUploadOrUploaded(DmsRequest dmsRequest) {
		Client client;
		WebTarget target;
		ObjectMapper mapper = new ObjectMapper();
		System.out.println(dmsRequest.getApplNo() + "  " + dmsRequest.getStateCd() + "  " + dmsRequest.getRegnNo()
				+ "  " + dmsRequest.getPurCd() + "   " + dmsRequest.getServiceRgn() + "   "
				+ dmsRequest.getVhClassType());
		try {
			client = ClientBuilder.newClient();

			if (!CommonUtils.isNullOrBlank(dmsRequest.getPortalCd())
					&& dmsRequest.getPortalCd().equalsIgnoreCase("OP")) {
				target = client.target(dmsRequest.getDmsServiceUrl() + CommonConstant.DOC_LIST)
						.queryParam("applno", dmsRequest.getApplNo()).queryParam("state", dmsRequest.getStateCd())
						.queryParam("purpose", dmsRequest.getPurCd())
						// .queryParam("authMode", dmsRequest.getAuthType())
						.queryParam("permit", dmsRequest.getPmtType())
						.queryParam("transType", dmsRequest.getTransType()).queryParam("j_key", dmsRequest.getjKey())
						.queryParam("j_securityKey", dmsRequest.getjSecurityKey());
			} else {
				target = client.target(dmsRequest.getDmsServiceUrl() + CommonConstant.DOC_LIST)
						.queryParam("applno", dmsRequest.getApplNo()).queryParam("state", dmsRequest.getStateCd())
						.queryParam("regNo", dmsRequest.getRegnNo()).queryParam("purpose", dmsRequest.getPurCd())
						.queryParam("authMode", dmsRequest.getAuthType())
						.queryParam("serviceRgn", dmsRequest.getServiceRgn())
						.queryParam("vhClassType", dmsRequest.getVhClassType())
						.queryParam("j_key", dmsRequest.getjKey())
						.queryParam("j_securityKey", dmsRequest.getjSecurityKey());
			}

			String trgt = target.toString();
			String jsonStr = target.request().get(String.class);
			DmsDocument dmsDocument = mapper.readValue(jsonStr, DmsDocument.class);
			return dmsDocument;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
			e.getMessage();
			return null;
		}
	}

	// ===================upload documents=============================
	public ServiceResponse uploadDocumentApiCall(DmsFileUploadDetail dmsFileUploadDetail, DmsRequest request) {
		ServiceResponse serviceResponse = null;
		try {
			ObjectMapper mapper = new ObjectMapper();
			String jsonInString = mapper.writeValueAsString(dmsFileUploadDetail);
			Client clientUpload = ClientBuilder.newClient();
			WebTarget targetUpload = clientUpload.target(request.getDmsServiceUrl() + CommonConstant.DOC_UPLOAD);
			String responseUpload = targetUpload.request(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
					.post(Entity.json(jsonInString), String.class);

			JSONObject jsonObject = new JSONObject(responseUpload);
			serviceResponse = new ServiceResponse();
			serviceResponse.setMessage(jsonObject.get("message").toString());
			serviceResponse.setStatusValue(jsonObject.get("statusCode").toString());
			return serviceResponse;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return serviceResponse;
	}

	// ===========update documents=======================================

	public ServiceResponse updateDocumentApiCall(DmsFileUploadDetail dmsFileUploadDetail, DmsRequest request) {
		ServiceResponse serviceResponse = null;
		try {
			ObjectMapper mapper = new ObjectMapper();
			String jsonInString = mapper.writeValueAsString(dmsFileUploadDetail);
			Client clientUpload = ClientBuilder.newClient();
			WebTarget targetUpload = clientUpload.target(request.getDmsServiceUrl() + CommonConstant.DOC_UPDATE);
			String responseUpload = targetUpload.request(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
					.post(Entity.json(jsonInString), String.class);

			JSONObject jsonObject = new JSONObject(responseUpload);

			serviceResponse = new ServiceResponse();
			serviceResponse.setMessage(jsonObject.get("message").toString());
			serviceResponse.setStatusValue(jsonObject.get("statusCode").toString());
			return serviceResponse;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return serviceResponse;
	}
	// ++++++++++++++++++++++++++

	public String getDmsUploadedFileUrl(String appNo, String catId, DmsRequest dmsRequest) {
		String docUrl = null;
		try {
			// getKeyForUploadedFile(dmsDocumentUpload, uploadedDocs);

			Client client = ClientBuilder.newClient();
			WebTarget target = client.target(dmsRequest.getDmsServiceUrl() + CommonConstant.DOC_KEY + "/" + appNo);
			String response = target.request().get(String.class);
			JSONObject jsonObject = new JSONObject(response);
			JSONArray jsonArray = jsonObject.getJSONArray("vtDocuments");
			String key = "";
			for (int i = 0; i < jsonArray.length(); i++) {
				String docCatid = (String) ((JSONObject) jsonArray.get(i)).get("doc_catg_id");
				if (docCatid.equalsIgnoreCase(catId)) {
					key = (String) ((JSONObject) jsonArray.get(i)).get("doc_object_id");
					break;
				}
			}
			if (key != null) {
				docUrl = dmsRequest.getDmsServiceUrl() + CommonConstant.DOC_VIEW + "/" + key;
			}
			LOGGER.info("getDmsUploadedFileUrl docUrl =========== " + docUrl);
			return docUrl;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
			return docUrl;
		}
	}

	// ========= convert image file to pdf=====================
	public String imageToPdf(String filePath, String inputFile) {
		Document document = new Document();

		String input = filePath + File.separator + inputFile;
		String[] fileSplt = inputFile.split("\\.");
		String outputFile = fileSplt[0] + ".pdf";
		String output = filePath + File.separator + outputFile;
		try {
			FileOutputStream fos = new FileOutputStream(output);
			PdfWriter writer = PdfWriter.getInstance(document, fos);
			writer.open();
			document.open();
			document.add(Image.getInstance(input));
			document.close();
			writer.close();
			fos.close();
			return outputFile;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
			return null;
		}
	}

	// match the purpose code
	public boolean getMatchPurposeCode(String purCode1, String purCode2) {
		if (purCode2 != null && purCode1 != null) {
			String[] purcodes2 = purCode2.split(",");
			String[] purcodes1 = purCode1.split(",");
			for (String pc2 : purcodes2) {
				for (String pc1 : purcodes1) {
					if (pc1.equalsIgnoreCase(pc2)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	public String getFileType(String fileName) {
		String[] fileSplt = fileName.split("\\.");
		String fileExt = fileSplt[fileSplt.length - 1];

		if (fileExt.equalsIgnoreCase(CommonConstant.DOC_TYPE_PDF)) {
			return CommonConstant.DOC_TYPE_PDF;
		} else {
			return CommonConstant.DOC_TYPE_NONPDF;
		}
	}

	// ok
	public List<DocumentDetail> copyUploadedNonuploadedToDocumentList(DmsDocumentUpload dmsDocumentUpload) {
		List<DocumentDetail> documentList = new ArrayList<DocumentDetail>();
		List<DocumentDetail> uploadedList = dmsDocumentUpload.getDmsDocument().getUploadedList();
		List<DocumentDetail> nonUploadedList = dmsDocumentUpload.getDmsDocument().getNonUploadedList();
		DocumentDetail doc;
		for (DocumentDetail uploadDoc : uploadedList) {
			doc = uploadDoc;
			if (doc.getDocUploaded()) {
				String docUrl = getDmsUploadedFileUrl(dmsDocumentUpload.getDmsDocument().getApplno(), doc.getCatId(),
						dmsDocumentUpload.getDmsRequest());
				doc.getDmsUpload().setDocUrl(docUrl);
				doc.getDmsUpload().setDmsUploaded(true);
				doc.getDmsUpload().setDmsUploadedAlready(true);
				doc.setSelectOrder(2);
				if (doc.getSubcategoryMasterData() == null) {
					doc.setSubcategoryMasterData(new SubcategoryMasterData());
				}
				uploadDoc.setSelectOrder(2);
			}
			documentList.add(doc);
		}

		for (DocumentDetail nonUploadDoc : nonUploadedList) {
			doc = nonUploadDoc;
			if (doc.getSubcategoryMasterData() == null) {
				doc.setSubcategoryMasterData(new SubcategoryMasterData());
			}
			documentList.add(doc);
		}
		return documentList;
	}

	// ok
	public List<DocumentDetail> setFlag(DmsDocumentUpload dmsDocumentUpload) {
		List<DocumentDetail> uploadedList = dmsDocumentUpload.getDmsDocument().getUploadedList();
		for (DocumentDetail uploadDoc : uploadedList) {
			if (uploadDoc.getDocUploaded()) {
				String docUrl = getDmsUploadedFileUrl(dmsDocumentUpload.getDmsDocument().getApplno(),
						uploadDoc.getCatId(), dmsDocumentUpload.getDmsRequest());
				uploadDoc.getDmsUpload().setDocUrl(docUrl);
				uploadDoc.getDmsUpload().setDmsUploaded(true);
				uploadDoc.getDmsUpload().setDmsUploadedAlready(true);
				uploadDoc.setSelectOrder(2);
				if (uploadDoc.getSubcategoryMasterData() == null) {
					uploadDoc.setSubcategoryMasterData(new SubcategoryMasterData());
				}
				uploadDoc.setSelectOrder(2);
			}

		}
		return uploadedList;
	}

	public List<DocumentDetail> configureNonUploaded(DmsDocumentUpload dmsDocumentUpload) {
		List<DocumentDetail> nonUploadedList = dmsDocumentUpload.getDmsDocument().getNonUploadedList();
		for (DocumentDetail nonUploadDoc : nonUploadedList) {
			if (nonUploadDoc.getSubcategoryMasterData() == null) {
				nonUploadDoc.setSubcategoryMasterData(new SubcategoryMasterData());
			}

		}
		return nonUploadedList;
	}

	// public DocumentDetail copyDoc(DocumentDetail doc){
	//
	// DocumentDetail allDoc;
	// allDoc = new DocumentDetail();
	// allDoc.setCatId(doc.getCatId());
	// allDoc.setCatName(doc.getCatName());
	// allDoc.setMandatory(doc.getMandatory());
	// allDoc.setDocUploaded(doc.getDocUploaded());
	// allDoc.setFileName(doc.getFileName());
	// allDoc.setUniqueRefNo(doc.getUniqueRefNo());
	// allDoc.setDocVerified(doc.getDocVerified());
	// allDoc.setDocApproved(doc.getDocApproved());
	// allDoc.setDocRecieved(doc.getDocRecieved());
	// allDoc.setTempDocApproved(doc.getTempDocApproved());
	// allDoc.setSubcategoryMasterData(doc.getSubcategoryMasterData());
	// allDoc.setSubcategoryMasterDataList(doc.getSubcategoryMasterDataList());
	// allDoc.setObjectId(doc.getObjectId());
	// allDoc.setFile(doc.getFile());
	// allDoc.setApiFile(doc.getApiFile());
	// allDoc.setMessage(doc.getMessage());
	// allDoc.setDocUploadedDate(doc.getDocUploadedDate());
	// allDoc.setDocUrl(doc.getDocUrl());
	// allDoc.setDmsUpload(doc.getDmsUpload());
	// return allDoc;
	// }

	public boolean saveDmsEsignDetails(DmsEsignDetailsUpdateRequest updateRequest, String uploadDocUrl) {
		boolean status = false;
		try {
			ObjectMapper mapper = new ObjectMapper();

			String jsonInString = mapper.writeValueAsString(updateRequest);
			Client client = ClientBuilder.newClient();
			WebTarget targetUpload = client.target(uploadDocUrl);
			String responseUpload = targetUpload.request(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
					.post(Entity.json(jsonInString), String.class);

			if (CommonConstant.SUCCESS.equalsIgnoreCase(responseUpload)) {
				status = true;
				status = true;
			}
			return status;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return status;
	}

	private DmsEsignDetailsUpdateRequest prepareUpdateReqObj(DmsDocumentUpload dmsDocumentUpload,
			DocumentDetail documentDetail, String uploadedFrom) {
		DmsEsignDetailsUpdateRequest updateReq = new DmsEsignDetailsUpdateRequest();
		updateReq.setStateCd(dmsDocumentUpload.getDmsDocument().getState());
		updateReq.setOffCode(dmsDocumentUpload.getDmsRequest().getOfficeCd());
		updateReq.setPurCd(dmsDocumentUpload.getDmsDocument().getPurposeCode());
		updateReq.setApplNo(dmsDocumentUpload.getDmsDocument().getApplno());
		updateReq.setUploadedFrom(uploadedFrom);
		updateReq.setCatId(documentDetail.getCatId());
		updateReq.setCatName(documentDetail.getCatName());
		updateReq.setSignerName(documentDetail.getDmsUpload().getSignerName());

		LOGGER.info("signer name == " + documentDetail.getDmsUpload().getSignerName());
		return updateReq;

	}

	public String getKeyForUploadedFile(DmsDocumentUpload dmsDocumentUpload, DocumentDetail document) {
		String key = "";
		try {
			DmsRequest request = dmsDocumentUpload.getDmsRequest();
			Client client = ClientBuilder.newClient();
			WebTarget target = client.target(request.getDmsServiceUrl() + CommonConstant.DOC_KEY + "/"
					+ dmsDocumentUpload.getDmsDocument().getApplno());
			String response = target.request().get(String.class);
			JSONObject jsonObject = new JSONObject(response);
			JSONArray jsonArray = jsonObject.getJSONArray("vtDocuments");

			for (int i = 0; i < jsonArray.length(); i++) {
				String docCatid = (String) ((JSONObject) jsonArray.get(i)).get("doc_catg_id");
				if (docCatid.equalsIgnoreCase(document.getCatId())) {
					key = (String) ((JSONObject) jsonArray.get(i)).get("doc_object_id");
					break;
				}
			}
			return key;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}

		return key;
	}

	public String getKey(DmsFileUploadDetail dmsFileUploadDetail, DocumentDetail document, String getKeyUrl) {
		String key = "";
		try {
			Client client = ClientBuilder.newClient();
			WebTarget target = client.target(getKeyUrl + dmsFileUploadDetail.getApplno());
			String response = target.request().get(String.class);
			JSONObject jsonObject = new JSONObject(response);
			JSONArray jsonArray = jsonObject.getJSONArray("vtDocuments");

			for (int i = 0; i < jsonArray.length(); i++) {
				String docCatid = (String) ((JSONObject) jsonArray.get(i)).get("doc_catg_id");
				if (docCatid.equalsIgnoreCase(document.getCatId())) {
					key = (String) ((JSONObject) jsonArray.get(i)).get("doc_object_id");
					break;
				}
			}
			return key;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}

		return key;
	}

	public static byte[] getKeyBytes(String key) throws UnsupportedEncodingException {
		byte[] keyBytes = new byte[16];
		byte[] parameterKeyBytes = key.getBytes(CommonConstant.characterEncoding);
		System.arraycopy(parameterKeyBytes, 0, keyBytes, 0, Math.min(parameterKeyBytes.length, keyBytes.length));
		return keyBytes;
	}

	public static String decrypt(String encryptedText, String key) {

		try {
			byte[] cipheredBytes = Base64.decodeBase64(encryptedText);
			byte[] keyBytes = getKeyBytes(key);
			return new String(decrypt(cipheredBytes, keyBytes, keyBytes), CommonConstant.characterEncoding);
		} catch (Exception e) {
			//
			LOGGER.error(e.getMessage());
		}
		return null;

	}

	public static byte[] decrypt(byte[] cipherText, byte[] key, byte[] initialVector) {

		try {

			Cipher cipher = Cipher.getInstance(CommonConstant.cipherTransformation);
			SecretKeySpec secretKeySpecy = new SecretKeySpec(key, CommonConstant.aesEncryptionAlgorithm);
			IvParameterSpec ivParameterSpec = new IvParameterSpec(initialVector);
			cipher.init(Cipher.DECRYPT_MODE, secretKeySpecy, ivParameterSpec);
			cipherText = cipher.doFinal(cipherText);
			return cipherText;
		} catch (Exception e) {
			e.printStackTrace();
			LOGGER.error(e.getMessage());
		}
		return null;

	}

	public boolean saveDoublesignPendingRecords(DoublesignPendingRecords pendingRecords, String saveUrl) {
		boolean status = false;
		try {
			ObjectMapper mapper = new ObjectMapper();

			String jsonInString = mapper.writeValueAsString(pendingRecords);
			LOGGER.info("saveDoublesignPendingRecords url === " + saveUrl);
			Client client = ClientBuilder.newClient();
			WebTarget targetUpload = client.target(saveUrl);
			String responseUpload = targetUpload.request(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
					.post(Entity.json(jsonInString), String.class);

			if (CommonConstant.SUCCESS.equalsIgnoreCase(responseUpload)) {
				status = true;
			}
			return status;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return status;
	}

	public boolean moveDoublesignPendingHistory(DoublesignPendingRecords pendingRecords, String moveUrl) {
		boolean status = false;
		try {
			ObjectMapper mapper = new ObjectMapper();

			String jsonInString = mapper.writeValueAsString(pendingRecords);
			LOGGER.info("moveDoublesignPendingHistory url === " + moveUrl);
			Client client = ClientBuilder.newClient();
			WebTarget targetUpload = client.target(moveUrl);
			String responseUpload = targetUpload.request(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
					.post(Entity.json(jsonInString), String.class);

			if (CommonConstant.SUCCESS.equalsIgnoreCase(responseUpload)) {
				status = true;
			}
			return status;
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return status;
	}

	public static void getFileFromDms(String sourceFileLoc, String dmsFileUrl) throws IOException {
		BufferedInputStream in = null;
		File file = null;
		FileOutputStream fileOutputStream = null;

		in = new BufferedInputStream(new URL(dmsFileUrl).openStream());
		file = new File(sourceFileLoc);
		file.createNewFile();
		fileOutputStream = new FileOutputStream(sourceFileLoc);
		byte dataBuffer[] = new byte[1024];
		int bytesRead;
		while ((bytesRead = in.read(dataBuffer, 0, 1024)) != -1) {
			fileOutputStream.write(dataBuffer, 0, bytesRead);
		}
		in.close();
		fileOutputStream.close();

	}

}
